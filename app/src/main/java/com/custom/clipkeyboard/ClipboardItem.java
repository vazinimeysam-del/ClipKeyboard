package com.custom.clipkeyboard;

public class ClipboardItem {
    public final long id;
    public final int copyNumber;
    public final String content;
    public final boolean pinned;
    public final long createdAt;

    public ClipboardItem(long id, int copyNumber, String content, boolean pinned, long createdAt) {
        this.id = id;
        this.copyNumber = copyNumber;
        this.content = content;
        this.pinned = pinned;
        this.createdAt = createdAt;
    }
}
