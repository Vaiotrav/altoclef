package adris.altoclef.ui;

import adris.altoclef.Debug;
import adris.altoclef.multiversion.entity.PlayerVer;
import adris.altoclef.util.time.BaseTimer;
import adris.altoclef.util.time.TimerReal;
import java.util.Comparator;
import java.util.PriorityQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

public class MessageSender {
   private static final int FAST_LIMIT = 6;
   private static final int SLOW_LIMIT = 3;
   private final PriorityQueue<MessageSender.BaseMessage> whisperQueue = new PriorityQueue<>(
      Comparator.<MessageSender.BaseMessage>comparingInt(msg -> msg.priority.getImportance()).thenComparingInt(msg -> msg.index)
   );
   private final BaseTimer fastSendTimer = new TimerReal(0.3F);
   private final BaseTimer bigSendTimer = new TimerReal(3.5);
   private final BaseTimer bigBigSendTimer = new TimerReal(10.0);
   private int messageCounter = 0;
   private int fastCount;
   private int slowCount;

   public void tick() {
      if (this.canSendMessage() && !this.whisperQueue.isEmpty()) {
         MessageSender.BaseMessage msg = this.whisperQueue.poll();
         assert msg != null;
         this.sendChatUpdateTimers(msg);
      }
   }

   public void enqueueWhisper(String username, String message, MessagePriority priority) {
      this.whisperQueue.add(new MessageSender.Whisper(username, message, priority, this.messageCounter++));
   }

   public void enqueueChat(String message, MessagePriority priority) {
      this.whisperQueue.add(new MessageSender.ChatMessage(message, priority, this.messageCounter++));
   }

   private boolean canSendMessage() {
      return this.bigBigSendTimer.elapsed() && this.bigSendTimer.elapsed() && this.fastSendTimer.elapsed();
   }

   private void sendChatUpdateTimers(MessageSender.BaseMessage message) {
      this.sendChatInstant(message.getChatInput(), message instanceof MessageSender.Whisper);
      this.fastSendTimer.reset();
      this.fastCount++;
      if (this.fastCount >= 6) {
         this.bigSendTimer.reset();
         this.fastCount = 0;
         this.slowCount++;
         if (this.slowCount >= 3) {
            this.bigBigSendTimer.reset();
            this.slowCount = 0;
         }
      }
   }

   private void sendChatInstant(String message, boolean command) {
      if (Minecraft.getInstance().player == null) {
         Debug.logError("Failed to send chat message as no client loaded.");
      } else {
         ClientPacketListener networkHandler = Minecraft.getInstance().getConnection();
         assert networkHandler != null;
         if (command) {
            PlayerVer.sendChatCommand(Minecraft.getInstance().player, message); // chat-ok: butler whisper reply to another player
         } else {
            PlayerVer.sendChatMessage(Minecraft.getInstance().player, message); // chat-ok: butler reply to another player
         }
      }
   }

   private abstract static class BaseMessage {
      public MessagePriority priority;
      public int index;

      public BaseMessage(MessagePriority priority, int index) {
         this.priority = priority;
         this.index = index;
      }

      public abstract String getChatInput();
   }

   private static class ChatMessage extends MessageSender.BaseMessage {
      public String message;

      public ChatMessage(String message, MessagePriority priority, int index) {
         super(priority, index);
         this.message = message;
      }

      @Override
      public String getChatInput() {
         return this.message;
      }
   }

   private static class Whisper extends MessageSender.BaseMessage {
      public String username;
      public String message;

      public Whisper(String username, String message, MessagePriority priority, int index) {
         super(priority, index);
         this.username = username;
         this.message = message;
      }

      @Override
      public String getChatInput() {
         return "msg " + this.username + " " + this.message;
      }
   }
}
