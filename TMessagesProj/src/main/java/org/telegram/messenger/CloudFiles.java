package org.telegram.messenger;

import android.os.SystemClock;

import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Files of stories that the server keeps in a cloud storage. Asked for a part of such a file, the server answers with a
 * link that is good for ten minutes, and the app loads the parts from there. Whenever that does not work, the server is
 * asked to pass the file on itself. All methods are called on the stage queue.
 */
public final class CloudFiles {

    /** Gets the part, or null and whether the link may have been too old. */
    public interface Callback {
        void run(TLRPC.TL_upload_file part, boolean refused);
    }

    /** One part that is being loaded. */
    public static final class Load {
        private volatile boolean cancelled;

        /** The callback will not be called any more. */
        public void cancel() {
            cancelled = true;
        }
    }

    private static final class Link {
        final String address;
        final long until;

        Link(String address, long until) {
            this.address = address;
            this.until = until;
        }
    }

    private static final long LINK_GOOD = 9 * 60 * 1000, AVOID = 2 * 60 * 1000;

    private static final HashMap<String, Link> links = new HashMap<>();
    private static final ThreadPoolExecutor threads = new ThreadPoolExecutor(6, 6, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
    private static long avoidUntil;

    static {
        threads.allowCoreThreadTimeOut(true);
    }

    private CloudFiles() {}

    /** What the links of a file are remembered by, or null. */
    public static String name(TLRPC.InputFileLocation location) {
        if (location instanceof TLRPC.TL_inputDocumentFileLocation || location instanceof TLRPC.TL_inputPhotoFileLocation) {
            return location.id + "_" + location.thumb_size;
        }
        return null;
    }

    /** Whether to ask the server for links. Somebody who uses a proxy does not want other connections. */
    public static boolean usable() {
        return !SharedConfig.isProxyEnabled() && SystemClock.elapsedRealtime() >= avoidUntil;
    }

    /** The link in an answer of the server, or null if it is none. */
    public static String read(TLRPC.TL_upload_fileCdnRedirect answer) {
        if (answer.dc_id != 0 || answer.file_token == null) {
            return null;
        }
        final String address = new String(answer.file_token, StandardCharsets.UTF_8);
        return address.startsWith("https://") ? address : null;
    }

    public static void remember(String name, String address) {
        final long now = SystemClock.elapsedRealtime();
        for (Iterator<Link> i = links.values().iterator(); i.hasNext(); ) {
            if (i.next().until <= now) {
                i.remove();
            }
        }
        links.put(name, new Link(address, now + LINK_GOOD));
    }

    public static void forget(String name) {
        links.remove(name);
    }

    /** A link that is still good, or null. */
    public static String link(String name) {
        final Link link = name == null || !usable() ? null : links.get(name);
        return link == null || link.until <= SystemClock.elapsedRealtime() ? null : link.address;
    }

    public static Load load(String address, long offset, int limit, Callback callback) {
        final Load load = new Load();
        threads.execute(() -> {
            byte[] bytes = null;
            boolean refused = false;
            int count = 0;
            if (load.cancelled) {
                return;
            }
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(address).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setUseCaches(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(12000);
                connection.setRequestProperty("Accept-Encoding", "identity");
                connection.setRequestProperty("Range", "bytes=" + offset + "-" + (offset + limit - 1));
                final int code = connection.getResponseCode();
                if (code == 416) { // behind the end
                    bytes = new byte[0];
                } else if (code == 206 || code == 200 && offset == 0) {
                    final int length = connection.getContentLength();
                    if (length >= 0 && length <= limit) {
                        final byte[] into = new byte[length];
                        try (InputStream in = connection.getInputStream()) {
                            while (count < length && !load.cancelled) {
                                final int n = in.read(into, count, length - count);
                                if (n < 0) {
                                    break;
                                }
                                count += n;
                            }
                        }
                        if (count == length) {
                            bytes = into;
                        }
                    }
                } else {
                    refused = code < 500;
                }
            } catch (Exception e) {
                // Not the exception itself: it can have the link in it.
                FileLog.e("loading from the cloud storage: " + e.getClass().getSimpleName());
            }
            if (bytes == null && connection != null) {
                connection.disconnect();
            }
            final byte[] result = bytes;
            final boolean old = refused;
            Utilities.stageQueue.postRunnable(() -> {
                if (load.cancelled) {
                    return;
                }
                TLRPC.TL_upload_file part = null;
                if (result != null) {
                    try {
                        final NativeByteBuffer buffer = new NativeByteBuffer(Math.max(1, result.length));
                        buffer.writeBytes(result);
                        buffer.buffer.position(0);
                        buffer.buffer.limit(result.length);
                        part = new TLRPC.TL_upload_file();
                        part.type = new TLRPC.TL_storage_fileUnknown();
                        part.bytes = buffer;
                        part.networkType = ApplicationLoader.getCurrentNetworkType();
                    } catch (Exception e) {
                        FileLog.e(e);
                        part = null;
                    }
                } else if (!old) {
                    avoidUntil = SystemClock.elapsedRealtime() + AVOID;
                }
                callback.run(part, old || part == null && result != null);
                if (part != null) {
                    part.freeResources();
                }
            });
        });
        return load;
    }
}
