package dev.che1s.cerweb;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/** Writes full-frame RGBA APNG images so translucent pixels keep their original alpha. */
final class ApngWriter {
    private static final byte[] SIGNATURE = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'
    };

    private ApngWriter() {}

    static byte[] encode(PackAssets.IconImage image) throws IOException {
        if (image.frames().isEmpty()) throw new IllegalArgumentException("animation has no frames");
        BufferedImage first = image.frames().getFirst();
        var png = new ByteArrayOutputStream();
        png.write(SIGNATURE);

        var header = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(header)) {
            out.writeInt(first.getWidth());
            out.writeInt(first.getHeight());
            out.writeByte(8); // bit depth
            out.writeByte(6); // RGBA
            out.writeByte(0); // deflate
            out.writeByte(0); // adaptive filtering
            out.writeByte(0); // no interlacing
        }
        chunk(png, "IHDR", header.toByteArray());

        var animation = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(animation)) {
            out.writeInt(image.frames().size());
            out.writeInt(0); // loop forever
        }
        chunk(png, "acTL", animation.toByteArray());

        int sequence = 0;
        for (int index = 0; index < image.frames().size(); index++) {
            BufferedImage frame = image.frames().get(index);
            if (frame.getWidth() != first.getWidth() || frame.getHeight() != first.getHeight())
                throw new IllegalArgumentException("APNG frame dimensions must match");
            chunk(png, "fcTL", frameControl(sequence++, frame, image.frameTicks().get(index)));
            byte[] compressed = scanlines(frame);
            if (index == 0) {
                chunk(png, "IDAT", compressed);
            } else {
                var data = new ByteArrayOutputStream();
                try (var out = new DataOutputStream(data)) {
                    out.writeInt(sequence++);
                    out.write(compressed);
                }
                chunk(png, "fdAT", data.toByteArray());
            }
        }
        chunk(png, "IEND", new byte[0]);
        return png.toByteArray();
    }

    private static byte[] frameControl(int sequence, BufferedImage frame, int ticks) throws IOException {
        int milliseconds = Math.max(1, ticks) * 50;
        int divisor = gcd(milliseconds, 1000);
        int delayNumerator = milliseconds / divisor;
        int delayDenominator = 1000 / divisor;
        var data = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(data)) {
            out.writeInt(sequence);
            out.writeInt(frame.getWidth());
            out.writeInt(frame.getHeight());
            out.writeInt(0);
            out.writeInt(0);
            out.writeShort(delayNumerator);
            out.writeShort(delayDenominator);
            out.writeByte(0); // do not dispose; every frame replaces the full canvas
            out.writeByte(0); // source replaces the previous frame, including transparency
        }
        return data.toByteArray();
    }

    private static byte[] scanlines(BufferedImage frame) {
        int width = frame.getWidth();
        int height = frame.getHeight();
        byte[] raw = new byte[(width * 4 + 1) * height];
        int offset = 0;
        for (int y = 0; y < height; y++) {
            raw[offset++] = 0;
            for (int x = 0; x < width; x++) {
                int argb = frame.getRGB(x, y);
                raw[offset++] = (byte) (argb >>> 16);
                raw[offset++] = (byte) (argb >>> 8);
                raw[offset++] = (byte) argb;
                raw[offset++] = (byte) (argb >>> 24);
            }
        }
        var deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setInput(raw);
            deflater.finish();
            var compressed = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) {
                int count = deflater.deflate(buffer);
                compressed.write(buffer, 0, count);
            }
            return compressed.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static void chunk(ByteArrayOutputStream png, String type, byte[] data) throws IOException {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        var out = new DataOutputStream(png);
        out.writeInt(data.length);
        out.write(name);
        out.write(data);
        var crc = new CRC32();
        crc.update(name);
        crc.update(data);
        out.writeInt((int) crc.getValue());
    }

    private static int gcd(int left, int right) {
        while (right != 0) {
            int next = left % right;
            left = right;
            right = next;
        }
        return left;
    }
}
