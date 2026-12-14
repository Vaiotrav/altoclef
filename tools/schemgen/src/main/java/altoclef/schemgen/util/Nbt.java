package altoclef.schemgen.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Tiny NBT model. Compounds are {@link LinkedHashMap}s; values are boxed Java types:
 * Byte, Short, Integer, Long, Float, Double, String, byte[], int[], long[], {@link NList}, {@link Map}.
 */
public final class Nbt {
    private Nbt() {
    }

    /** A typed list (NBT lists carry one element type). */
    public static final class NList extends ArrayList<Object> {
        public final int elementType;

        public NList(int elementType) {
            this.elementType = elementType;
        }

        public static NList ofInts(int... values) {
            NList l = new NList(TAG_INT);
            for (int v : values) l.add(v);
            return l;
        }

        public static NList ofDoubles(double... values) {
            NList l = new NList(TAG_DOUBLE);
            for (double v : values) l.add(v);
            return l;
        }

        public static NList ofCompounds() {
            return new NList(TAG_COMPOUND);
        }
    }

    public static final int TAG_END = 0, TAG_BYTE = 1, TAG_SHORT = 2, TAG_INT = 3, TAG_LONG = 4, TAG_FLOAT = 5,
            TAG_DOUBLE = 6, TAG_BYTE_ARRAY = 7, TAG_STRING = 8, TAG_LIST = 9, TAG_COMPOUND = 10, TAG_INT_ARRAY = 11,
            TAG_LONG_ARRAY = 12;

    public static Map<String, Object> compound() {
        return new LinkedHashMap<>();
    }

    static int typeOf(Object v) {
        if (v instanceof Byte) return TAG_BYTE;
        if (v instanceof Short) return TAG_SHORT;
        if (v instanceof Integer) return TAG_INT;
        if (v instanceof Long) return TAG_LONG;
        if (v instanceof Float) return TAG_FLOAT;
        if (v instanceof Double) return TAG_DOUBLE;
        if (v instanceof byte[]) return TAG_BYTE_ARRAY;
        if (v instanceof String) return TAG_STRING;
        if (v instanceof NList) return TAG_LIST;
        if (v instanceof Map) return TAG_COMPOUND;
        if (v instanceof int[]) return TAG_INT_ARRAY;
        if (v instanceof long[]) return TAG_LONG_ARRAY;
        if (v instanceof Boolean) return TAG_BYTE;
        throw new IllegalArgumentException("Not an NBT value: " + (v == null ? "null" : v.getClass()));
    }

    public static byte[] writeGzip(String rootName, Map<String, Object> root) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bos))) {
            out.writeByte(TAG_COMPOUND);
            writeUtf(out, rootName);
            writePayload(out, root);
        }
        return bos.toByteArray();
    }

    private static void writeUtf(DataOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        out.writeShort(b.length);
        out.write(b);
    }

    @SuppressWarnings("unchecked")
    private static void writePayload(DataOutputStream out, Object v) throws IOException {
        switch (typeOf(v)) {
            case TAG_BYTE -> out.writeByte(v instanceof Boolean bo ? (bo ? 1 : 0) : (Byte) v);
            case TAG_SHORT -> out.writeShort((Short) v);
            case TAG_INT -> out.writeInt((Integer) v);
            case TAG_LONG -> out.writeLong((Long) v);
            case TAG_FLOAT -> out.writeFloat((Float) v);
            case TAG_DOUBLE -> out.writeDouble((Double) v);
            case TAG_BYTE_ARRAY -> {
                byte[] a = (byte[]) v;
                out.writeInt(a.length);
                out.write(a);
            }
            case TAG_STRING -> writeUtf(out, (String) v);
            case TAG_LIST -> {
                NList l = (NList) v;
                out.writeByte(l.isEmpty() ? TAG_END : l.elementType);
                out.writeInt(l.size());
                for (Object o : l) {
                    if (typeOf(o) != l.elementType) {
                        throw new IllegalArgumentException("Mixed NBT list: " + l.elementType + " vs " + typeOf(o));
                    }
                    writePayload(out, o);
                }
            }
            case TAG_COMPOUND -> {
                for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                    out.writeByte(typeOf(e.getValue()));
                    writeUtf(out, e.getKey());
                    writePayload(out, e.getValue());
                }
                out.writeByte(TAG_END);
            }
            case TAG_INT_ARRAY -> {
                int[] a = (int[]) v;
                out.writeInt(a.length);
                for (int x : a) out.writeInt(x);
            }
            case TAG_LONG_ARRAY -> {
                long[] a = (long[]) v;
                out.writeInt(a.length);
                for (long x : a) out.writeLong(x);
            }
            default -> throw new IllegalStateException();
        }
    }

    // ------------------------------------------------------------------ reading (used by self-checks)

    public static Map<String, Object> readGzip(byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)))) {
            return readRoot(in);
        }
    }

    public static Map<String, Object> readGzip(InputStream raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
            return readRoot(in);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> readRoot(DataInputStream in) throws IOException {
        int type = in.readByte();
        if (type != TAG_COMPOUND) throw new IOException("root is not a compound");
        String name = in.readUTF();
        Map<String, Object> root = (Map<String, Object>) readPayload(in, TAG_COMPOUND);
        root.put("__rootName", name);
        return root;
    }

    private static Object readPayload(DataInputStream in, int type) throws IOException {
        switch (type) {
            case TAG_BYTE: return in.readByte();
            case TAG_SHORT: return in.readShort();
            case TAG_INT: return in.readInt();
            case TAG_LONG: return in.readLong();
            case TAG_FLOAT: return in.readFloat();
            case TAG_DOUBLE: return in.readDouble();
            case TAG_BYTE_ARRAY: {
                byte[] a = new byte[in.readInt()];
                in.readFully(a);
                return a;
            }
            case TAG_STRING: return in.readUTF();
            case TAG_LIST: {
                int et = in.readByte();
                int n = in.readInt();
                NList l = new NList(et);
                for (int k = 0; k < n; k++) l.add(readPayload(in, et));
                return l;
            }
            case TAG_COMPOUND: {
                Map<String, Object> m = new LinkedHashMap<>();
                while (true) {
                    int t = in.readByte();
                    if (t == TAG_END) return m;
                    String k = in.readUTF();
                    m.put(k, readPayload(in, t));
                }
            }
            case TAG_INT_ARRAY: {
                int[] a = new int[in.readInt()];
                for (int k = 0; k < a.length; k++) a[k] = in.readInt();
                return a;
            }
            case TAG_LONG_ARRAY: {
                long[] a = new long[in.readInt()];
                for (int k = 0; k < a.length; k++) a[k] = in.readLong();
                return a;
            }
            default: throw new IOException("bad tag type " + type);
        }
    }

    public static List<Object> list(Object o) {
        return (NList) o;
    }
}
