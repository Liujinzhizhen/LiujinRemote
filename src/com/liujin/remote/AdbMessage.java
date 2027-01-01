package com.liujin.remote;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** One ADB transport packet (24-byte little-endian header plus payload). */
final class AdbMessage {
    static final int A_CNXN = 0x4e584e43;
    static final int A_AUTH = 0x48545541;
    static final int A_OPEN = 0x4e45504f;
    static final int A_OKAY = 0x59414b4f;
    static final int A_CLSE = 0x45534c43;
    static final int A_WRTE = 0x45545257;
    static final int A_STLS = 0x534c5453;

    final int command;
    final int arg0;
    final int arg1;
    final byte[] data;
    final int checksum;
    final int magic;

    AdbMessage(int command, int arg0, int arg1, byte[] data) {
        this.command = command;
        this.arg0 = arg0;
        this.arg1 = arg1;
        this.data = data == null ? new byte[0] : data;
        int sum = 0;
        for (byte b : this.data) {
            sum += b & 0xFF;
        }
        this.checksum = sum;
        this.magic = command ^ 0xFFFFFFFF;
    }

    static AdbMessage read(DataInputStream in) throws IOException {
        byte[] header = new byte[24];
        in.readFully(header);
        ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int command = buffer.getInt();
        int arg0 = buffer.getInt();
        int arg1 = buffer.getInt();
        int dataLength = buffer.getInt();
        buffer.getInt(); // checksum
        int magic = buffer.getInt();
        if (magic != (command ^ 0xFFFFFFFF)) {
            throw new IOException("ADB 消息校验失败");
        }
        if (dataLength < 0 || dataLength > 4 * 1024 * 1024) {
            throw new IOException("ADB 消息长度异常: " + dataLength);
        }
        byte[] data = new byte[dataLength];
        if (dataLength > 0) {
            in.readFully(data);
        }
        return new AdbMessage(command, arg0, arg1, data);
    }

    void write(DataOutputStream out) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(command);
        buffer.putInt(arg0);
        buffer.putInt(arg1);
        buffer.putInt(data.length);
        buffer.putInt(checksum);
        buffer.putInt(magic);
        out.write(buffer.array());
        if (data.length > 0) {
            out.write(data);
        }
        out.flush();
    }
}
