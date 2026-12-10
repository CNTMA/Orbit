package dev.orbitvisual.discord;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;

import java.io.Closeable;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;

interface DiscordPipe extends Closeable {
    int read(byte[] bytes) throws IOException;
    void write(byte[] bytes) throws IOException;

    static DiscordPipe connect() throws IOException {
        if (Platform.isWindows()) {
            for (int i = 0; i < 10; i++) {
                var pipe = Windows.open("\\\\.\\pipe\\discord-ipc-" + i);
                if (pipe != null) return pipe;
            }
        } else {
            var directories = new LinkedHashSet<Path>();
            for (String key : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
                String value = System.getenv(key);
                if (value != null && !value.isBlank()) directories.add(Path.of(value));
            }
            directories.add(Path.of("/tmp"));
            for (Path dir : directories) {
                for (String sub : new String[]{"", "app/com.discordapp.Discord", "snap.discord"}) {
                    for (int i = 0; i < 10; i++) {
                        Path path = dir.resolve(sub).resolve("discord-ipc-" + i);
                        if (!Files.exists(path)) continue;
                        var socket = SocketChannel.open(StandardProtocolFamily.UNIX);
                        try {
                            socket.connect(UnixDomainSocketAddress.of(path));
                            socket.configureBlocking(false);
                            return new Unix(socket);
                        } catch (IOException ignored) {
                            socket.close();
                        }
                    }
                }
            }
        }
        throw new IOException("Discord IPC unavailable");
    }

    record Windows(WinNT.HANDLE handle, IntByReference count) implements DiscordPipe {
        static Windows open(String path) {
            var handle = Kernel32.INSTANCE.CreateFile(path, WinNT.GENERIC_READ | WinNT.GENERIC_WRITE,
                    0, null, WinNT.OPEN_EXISTING, 0, null);
            return WinBase.INVALID_HANDLE_VALUE.equals(handle) ? null : new Windows(handle, new IntByReference());
        }

        public int read(byte[] bytes) throws IOException {
            var api = Kernel32.INSTANCE;
            if (!api.PeekNamedPipe(handle, null, 0, null, count, null)) throw new IOException("Discord pipe closed");
            int available = Math.min(count.getValue(), bytes.length);
            if (available == 0) return 0;
            if (!api.ReadFile(handle, bytes, available, count, null)) throw new IOException("Discord pipe read failed");
            return count.getValue();
        }

        public void write(byte[] bytes) throws IOException {
            if (!Kernel32.INSTANCE.WriteFile(handle, bytes, bytes.length, count, null) || count.getValue() != bytes.length)
                throw new IOException("Discord pipe write failed");
        }

        public void close() { Kernel32.INSTANCE.CloseHandle(handle); }
    }

    record Unix(SocketChannel socket) implements DiscordPipe {
        public int read(byte[] bytes) throws IOException { return socket.read(ByteBuffer.wrap(bytes)); }

        public void write(byte[] bytes) throws IOException {
            var buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) {
                if (socket.write(buffer) == 0) throw new IOException("Discord pipe busy");
            }
        }

        public void close() throws IOException { socket.close(); }
    }
}
