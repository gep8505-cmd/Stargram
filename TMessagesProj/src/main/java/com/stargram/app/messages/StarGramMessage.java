package com.stargram.app.messages;

public class StarGramMessage {

    private final String id;
    private final String chatId;
    private final String senderId;
    private final String text;
    private final long timestamp;
    private final boolean outgoing;

    public StarGramMessage(
            String id,
            String chatId,
            String senderId,
            String text,
            long timestamp,
            boolean outgoing
    ) {
        this.id = id;
        this.chatId = chatId;
        this.senderId = senderId;
        this.text = text;
        this.timestamp = timestamp;
        this.outgoing = outgoing;
    }

    public String getId() {
        return id;
    }

    public String getChatId() {
        return chatId;
    }

    public String getSenderId() {
        return senderId;
    }

    public String getText() {
        return text;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public boolean isOutgoing() {
        return outgoing;
    }
}
