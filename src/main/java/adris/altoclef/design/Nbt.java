package adris.altoclef.design;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Minimal NBT reader/writer (the format of schematic files), pure Java. Compounds are {@link Compound} (an ordered
 * map), lists are {@link ListTag}, numbers are boxed Java numbers, arrays are {@code byte[]}, {@code int[]},
 * {@code long[]}. Files may be gzipped or not; reading detects which.
 */
public final class Nbt {
   public static final byte END = 0, BYTE = 1, SHORT = 2, INT = 3, LONG = 4, FLOAT = 5, DOUBLE = 6, BYTE_ARRAY = 7, STRING = 8,
      LIST = 9, COMPOUND = 10, INT_ARRAY = 11, LONG_ARRAY = 12;
   private static final int MAX_DEPTH = 512;

   private Nbt() {
   }

   /** A compound tag. Getters are lenient: a missing or mistyped entry gives the default. */
   public static final class Compound extends LinkedHashMap<String, Object> {
      public int getInt(String key, int def) {
         return this.get(key) instanceof Number n ? n.intValue() : def;
      }

      public long getLong(String key, long def) {
         return this.get(key) instanceof Number n ? n.longValue() : def;
      }

      public String getString(String key, String def) {
         return this.get(key) instanceof String s ? s : def;
      }

      public Compound getCompound(String key) {
         return this.get(key) instanceof Compound c ? c : null;
      }

      public ListTag getList(String key) {
         return this.get(key) instanceof ListTag l ? l : null;
      }

      public byte[] getByteArray(String key) {
         return this.get(key) instanceof byte[] b ? b : null;
      }

      public int[] getIntArray(String key) {
         return this.get(key) instanceof int[] a ? a : null;
      }

      public long[] getLongArray(String key) {
         return this.get(key) instanceof long[] a ? a : null;
      }

      /** Fluent put. */
      public Compound with(String key, Object value) {
         this.put(key, value);
         return this;
      }
   }

   /** A list tag; {@code elementType} is the tag id of its entries (END when empty). */
   public static final class ListTag extends ArrayList<Object> {
      public byte elementType;

      public ListTag() {
         this(END);
      }

      public ListTag(byte elementType) {
         this.elementType = elementType;
      }
   }

   /** The root compound and its name. */
   public record Named(String name, Compound root) {
   }

   // ------------------------------------------------------------ reading

   public static Named read(InputStream raw) throws IOException {
      BufferedInputStream in = new BufferedInputStream(raw);
      in.mark(2);
      int b0 = in.read();
      int b1 = in.read();
      in.reset();
      InputStream src = b0 == 0x1f && b1 == 0x8b ? new GZIPInputStream(in) : in;
      DataInputStream data = new DataInputStream(src);
      byte type = data.readByte();
      if (type != COMPOUND) {
         throw new IOException("Not an NBT file (root tag type " + type + ")");
      }

      String name = data.readUTF();
      return new Named(name, (Compound)readPayload(data, COMPOUND, 0));
   }

   private static Object readPayload(DataInputStream in, byte type, int depth) throws IOException {
      if (depth > MAX_DEPTH) {
         throw new IOException("NBT nested too deep");
      }

      switch (type) {
         case BYTE:
            return in.readByte();
         case SHORT:
            return in.readShort();
         case INT:
            return in.readInt();
         case LONG:
            return in.readLong();
         case FLOAT:
            return in.readFloat();
         case DOUBLE:
            return in.readDouble();
         case BYTE_ARRAY: {
            byte[] a = new byte[checkedLength(in.readInt())];
            in.readFully(a);
            return a;
         }
         case STRING:
            return in.readUTF();
         case LIST: {
            byte elem = in.readByte();
            int n = checkedLength(in.readInt());
            ListTag list = new ListTag(elem);
            for (int i = 0; i < n; i++) {
               list.add(readPayload(in, elem, depth + 1));
            }

            return list;
         }
         case COMPOUND: {
            Compound c = new Compound();
            while (true) {
               byte t = in.readByte();
               if (t == END) {
                  return c;
               }

               String key = in.readUTF();
               c.put(key, readPayload(in, t, depth + 1));
            }
         }
         case INT_ARRAY: {
            int[] a = new int[checkedLength(in.readInt())];
            for (int i = 0; i < a.length; i++) {
               a[i] = in.readInt();
            }

            return a;
         }
         case LONG_ARRAY: {
            long[] a = new long[checkedLength(in.readInt())];
            for (int i = 0; i < a.length; i++) {
               a[i] = in.readLong();
            }

            return a;
         }
         default:
            throw new IOException("Unknown NBT tag type " + type);
      }
   }

   private static int checkedLength(int n) throws IOException {
      if (n < 0 || n > 256_000_000) {
         throw new IOException("Bad NBT array length " + n);
      }

      return n;
   }

   // ------------------------------------------------------------ writing

   public static void write(OutputStream out, String rootName, Compound root, boolean gzip) throws IOException {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      DataOutputStream data = new DataOutputStream(buffer);
      data.writeByte(COMPOUND);
      data.writeUTF(rootName == null ? "" : rootName);
      writePayload(data, root);
      data.flush();
      if (gzip) {
         GZIPOutputStream gz = new GZIPOutputStream(out);
         buffer.writeTo(gz);
         gz.finish();
      } else {
         buffer.writeTo(out);
      }

      out.flush();
   }

   public static byte typeOf(Object v) {
      if (v instanceof Byte || v instanceof Boolean) {
         return BYTE;
      } else if (v instanceof Short) {
         return SHORT;
      } else if (v instanceof Integer) {
         return INT;
      } else if (v instanceof Long) {
         return LONG;
      } else if (v instanceof Float) {
         return FLOAT;
      } else if (v instanceof Double) {
         return DOUBLE;
      } else if (v instanceof byte[]) {
         return BYTE_ARRAY;
      } else if (v instanceof String) {
         return STRING;
      } else if (v instanceof ListTag || v instanceof List<?>) {
         return LIST;
      } else if (v instanceof Compound) {
         return COMPOUND;
      } else if (v instanceof int[]) {
         return INT_ARRAY;
      } else if (v instanceof long[]) {
         return LONG_ARRAY;
      }

      throw new IllegalArgumentException("Can't write " + (v == null ? "null" : v.getClass().getSimpleName()) + " as NBT");
   }

   private static void writePayload(DataOutputStream out, Object v) throws IOException {
      switch (typeOf(v)) {
         case BYTE -> out.writeByte(v instanceof Boolean b ? (b ? 1 : 0) : (Byte)v);
         case SHORT -> out.writeShort((Short)v);
         case INT -> out.writeInt((Integer)v);
         case LONG -> out.writeLong((Long)v);
         case FLOAT -> out.writeFloat((Float)v);
         case DOUBLE -> out.writeDouble((Double)v);
         case BYTE_ARRAY -> {
            byte[] a = (byte[])v;
            out.writeInt(a.length);
            out.write(a);
         }
         case STRING -> out.writeUTF((String)v);
         case LIST -> {
            List<?> list = (List<?>)v;
            byte elem = v instanceof ListTag lt && lt.elementType != END ? lt.elementType : list.isEmpty() ? END : typeOf(list.get(0));
            out.writeByte(elem);
            out.writeInt(list.size());
            for (Object o : list) {
               if (typeOf(o) != elem) {
                  throw new IllegalArgumentException("Mixed NBT list");
               }

               writePayload(out, o);
            }
         }
         case COMPOUND -> {
            for (var e : ((Compound)v).entrySet()) {
               out.writeByte(typeOf(e.getValue()));
               out.writeUTF(e.getKey());
               writePayload(out, e.getValue());
            }

            out.writeByte(END);
         }
         case INT_ARRAY -> {
            int[] a = (int[])v;
            out.writeInt(a.length);
            for (int i : a) {
               out.writeInt(i);
            }
         }
         case LONG_ARRAY -> {
            long[] a = (long[])v;
            out.writeInt(a.length);
            for (long l : a) {
               out.writeLong(l);
            }
         }
         default -> throw new IllegalStateException();
      }
   }

   /** Convenience: a compound from key/value pairs. */
   public static Compound compound(Object... kv) {
      Compound c = new Compound();
      for (int i = 0; i + 1 < kv.length; i += 2) {
         c.put((String)kv[i], kv[i + 1]);
      }

      return c;
   }

   /** Convenience: a list of compounds (or any one tag type). */
   public static ListTag list(byte elementType, List<?> items) {
      ListTag l = new ListTag(elementType);
      l.addAll(items);
      return l;
   }

   /** Convenience: an empty list of compounds. */
   public static ListTag emptyCompoundList() {
      return new ListTag(COMPOUND);
   }
}
