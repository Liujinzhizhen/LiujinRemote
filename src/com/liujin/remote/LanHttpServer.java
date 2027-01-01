package com.liujin.remote;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Small authenticated HTTP/1.1 server bound to the current LAN/Wi-Fi address.
 * All responses close the connection, which keeps the implementation small and
 * interoperable with curl, Python and common AI/desktop HTTP clients.
 */
final class LanHttpServer {
    private static final long MAX_JSON_BODY = 256 * 1024L;
    private static final long MAX_FILE_BYTES = 8L * 1024L * 1024L * 1024L;
    private static final int MAX_LIST_ENTRIES = 5000;
    private static final int HEADER_LIMIT = 64 * 1024;
    private static final int LINE_LIMIT = 16 * 1024;

    private final Context context;
    private final String bindAddress;
    private final int port;
    private final ServerSocket serverSocket;
    private final ExecutorService workers;
    private volatile boolean running = true;
    private Thread acceptThread;

    LanHttpServer(Context context, String bindAddress, int requestedPort)
            throws IOException {
        this.context = context.getApplicationContext();
        this.bindAddress = bindAddress;
        ServerSocket socket = new ServerSocket();
        try {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(bindAddress, requestedPort), 16);
            socket.setSoTimeout(1000);
        } catch (IOException error) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Nothing else to close.
            }
            throw error;
        }
        this.serverSocket = socket;
        this.port = socket.getLocalPort();
        this.workers = Executors.newFixedThreadPool(4);
    }

    int port() {
        return port;
    }

    String address() {
        return bindAddress;
    }

    void start() {
        if (acceptThread != null) {
            return;
        }
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        }, "liujin-lan-accept");
        acceptThread.start();
    }

    void stop() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // Already closed.
        }
        workers.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket socket = serverSocket.accept();
                if (!running) {
                    closeQuietly(socket);
                    break;
                }
                try {
                    workers.execute(new Runnable() {
                        @Override
                        public void run() {
                            handle(socket);
                        }
                    });
                } catch (RuntimeException rejected) {
                    closeQuietly(socket);
                }
            } catch (SocketTimeoutException ignored) {
                // Recheck the running flag.
            } catch (IOException error) {
                if (running) {
                    try {
                        Thread.sleep(100L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
    }

    private void handle(Socket socket) {
        try (Socket connection = socket) {
            connection.setSoTimeout(60000);
            connection.setTcpNoDelay(true);
            BufferedInputStream input = new BufferedInputStream(
                    connection.getInputStream(), 16384);
            BufferedOutputStream output = new BufferedOutputStream(
                    connection.getOutputStream(), 16384);
            Request request;
            try {
                request = Request.read(input);
            } catch (HttpError error) {
                sendError(output, error.status, error.getMessage());
                return;
            } catch (IOException error) {
                return;
            }
            try {
                requireAuth(request);
                route(request, input, output);
                output.flush();
            } catch (HttpError error) {
                try {
                    sendError(output, error.status, error.getMessage());
                    output.flush();
                } catch (IOException ignored) {
                    // Client disconnected.
                }
            } catch (Exception error) {
                DiagLog.event("lan api error: "
                        + error.getClass().getSimpleName()
                        + (error.getMessage() == null ? "" : ": " + error.getMessage()));
                try {
                    sendError(output, 500, "internal server error");
                    output.flush();
                } catch (IOException ignored) {
                    // Client disconnected.
                }
            }
        } catch (IOException ignored) {
            // Socket setup or client disconnect.
        }
    }

    private void requireAuth(Request request) throws HttpError {
        String expected = LanRemoteConfig.getOrCreateToken(context);
        String supplied = request.headers.get("x-liujin-token");
        if (supplied == null) {
            String authorization = request.headers.get("authorization");
            if (authorization != null
                    && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                supplied = authorization.substring(7).trim();
            }
        }
        if (supplied == null) {
            throw new HttpError(401, "unauthorized");
        }
        byte[] suppliedBytes = supplied.getBytes(StandardCharsets.UTF_8);
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(suppliedBytes, expectedBytes)) {
            throw new HttpError(401, "unauthorized");
        }
    }

    private void route(Request request, BufferedInputStream input,
                       BufferedOutputStream output) throws Exception {
        DiagLog.event("lan " + request.method + " " + request.path);
        String path = request.path;
        if ("/v1/ping".equals(path) || "/v1/info".equals(path)) {
            if (!"GET".equals(request.method)) {
                throw new HttpError(405, "method not allowed");
            }
            JSONObject info = buildInfo();
            if ("/v1/ping".equals(path)) {
                info.remove("device");
                info.remove("storage");
                info.remove("capabilities");
            }
            sendJson(output, 200, info);
            return;
        }
        if ("/v1/fs/list".equals(path)) {
            requireGet(request);
            listDirectory(request, output);
            return;
        }
        if ("/v1/file".equals(path)) {
            if ("GET".equals(request.method)) {
                downloadFile(request, output);
                return;
            }
            if ("PUT".equals(request.method) || "POST".equals(request.method)) {
                uploadFile(request, input, output);
                return;
            }
            throw new HttpError(405, "method not allowed");
        }
        if ("/v1/fs".equals(path)) {
            if ("DELETE".equals(request.method)) {
                deletePath(request, output);
                return;
            }
            throw new HttpError(405, "method not allowed");
        }
        if ("/v1/fs/mkdir".equals(path)) {
            if ("POST".equals(request.method)) {
                makeDirectory(request, output);
                return;
            }
            throw new HttpError(405, "method not allowed");
        }
        if ("/v1/shell".equals(path)) {
            if ("POST".equals(request.method)) {
                runShell(request, input, output);
                return;
            }
            throw new HttpError(405, "method not allowed");
        }
        if ("/v1/notify".equals(path)) {
            if ("POST".equals(request.method)) {
                postNotification(request, input, output);
                return;
            }
            throw new HttpError(405, "method not allowed");
        }
        throw new HttpError(404, "not found");
    }

    private void requireGet(Request request) throws HttpError {
        if (!"GET".equals(request.method)) {
            throw new HttpError(405, "method not allowed");
        }
    }

    private JSONObject buildInfo() throws JSONException {
        JSONObject info = new JSONObject();
        info.put("ok", true);
        info.put("service", "Liujin Remote");
        info.put("version", AppInfo.versionName(context));
        info.put("lanUrl", "http://" + bindAddress + ":" + port + "/");
        info.put("allowControl", LanRemoteConfig.allowControl(context));
        // Diagnostic: advances every five seconds while the master switch is
        // on, including while the activity is paused in the background.
        info.put("logRefreshAt", ExecutionLogStore.getUpdatedAt());
        JSONObject device = new JSONObject();
        device.put("manufacturer", Build.MANUFACTURER);
        device.put("model", Build.MODEL);
        device.put("android", Build.VERSION.RELEASE);
        device.put("sdk", Build.VERSION.SDK_INT);
        info.put("device", device);
        JSONObject storage = new JSONObject();
        storage.put("root", Environment.getExternalStorageDirectory().getAbsolutePath());
        storage.put("allFilesAccess", Environment.isExternalStorageManager());
        info.put("storage", storage);
        JSONObject capabilities = new JSONObject();
        capabilities.put("info", true);
        capabilities.put("list", true);
        capabilities.put("download", true);
        capabilities.put("upload", LanRemoteConfig.allowControl(context));
        capabilities.put("delete", LanRemoteConfig.allowControl(context));
        capabilities.put("mkdir", LanRemoteConfig.allowControl(context));
        capabilities.put("shell", LanRemoteConfig.allowControl(context)
                && !"none".equals(PrivilegedShell.availableBackend(context)));
        capabilities.put("notify", LanRemoteConfig.allowControl(context));
        capabilities.put("shellBackend", PrivilegedShell.availableBackend(context));
        info.put("capabilities", capabilities);
        return info;
    }

    private void listDirectory(Request request, BufferedOutputStream output)
            throws Exception {
        requireAllFilesAccess();
        String rawPath = request.query.get("path");
        File directory = resolveShared(rawPath, true);
        if (!directory.exists()) {
            throw new HttpError(404, "not found");
        }
        if (!directory.isDirectory()) {
            throw new HttpError(400, "path is not a directory");
        }
        File[] children = directory.listFiles();
        if (children == null) {
            throw new HttpError(403, "cannot read directory");
        }
        List<File> sorted = new ArrayList<File>();
        Collections.addAll(sorted, children);
        Collections.sort(sorted, new Comparator<File>() {
            @Override
            public int compare(File left, File right) {
                boolean leftDirectory = left.isDirectory();
                boolean rightDirectory = right.isDirectory();
                if (leftDirectory != rightDirectory) {
                    return leftDirectory ? -1 : 1;
                }
                return left.getName().compareToIgnoreCase(right.getName());
            }
        });
        JSONArray entries = new JSONArray();
        for (int i = 0; i < sorted.size() && i < MAX_LIST_ENTRIES; i++) {
            File child = sorted.get(i);
            JSONObject entry = new JSONObject();
            entry.put("name", child.getName());
            entry.put("type", child.isDirectory() ? "dir" : "file");
            entry.put("size", child.isDirectory() ? 0L : child.length());
            entry.put("modified", child.lastModified());
            entry.put("path", child.getAbsolutePath());
            entries.put(entry);
        }
        JSONObject response = new JSONObject();
        response.put("ok", true);
        response.put("path", directory.getAbsolutePath());
        response.put("entries", entries);
        response.put("truncated", sorted.size() > MAX_LIST_ENTRIES);
        sendJson(output, 200, response);
    }

    private void downloadFile(Request request, BufferedOutputStream output)
            throws Exception {
        requireAllFilesAccess();
        String rawPath = request.query.get("path");
        if (rawPath == null || rawPath.trim().isEmpty()) {
            throw new HttpError(400, "path is required");
        }
        File file = resolveShared(rawPath, false);
        if (!file.exists()) {
            throw new HttpError(404, "not found");
        }
        if (!file.isFile()) {
            throw new HttpError(400, "path is not a file");
        }
        long length = file.length();
        writeHeaders(output, 200, "application/octet-stream", length);
        FileInputStream stream = new FileInputStream(file);
        try {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
        } finally {
            stream.close();
        }
    }

    private void uploadFile(Request request, BufferedInputStream input,
                            BufferedOutputStream output) throws Exception {
        requireRemoteControl();
        requireAllFilesAccess();
        String rawPath = request.query.get("path");
        if (rawPath == null || rawPath.trim().isEmpty()) {
            throw new HttpError(400, "path is required");
        }
        File target = resolveShared(rawPath, false);
        File root = sharedRoot();
        if (target.equals(root)) {
            throw new HttpError(403, "cannot overwrite the shared storage root");
        }
        if (target.exists() && target.isDirectory()) {
            throw new HttpError(400, "target is a directory");
        }
        File parent = target.getParentFile();
        if (parent == null || !parent.isDirectory()) {
            throw new HttpError(400, "parent directory does not exist");
        }
        String rootPath = root.getAbsolutePath();
        String parentPath = parent.getCanonicalPath();
        if (!(parentPath.equals(rootPath)
                || parentPath.startsWith(rootPath + File.separator))) {
            throw new HttpError(403, "path outside shared storage");
        }
        if (request.contentLength < 0) {
            throw new HttpError(411, "Content-Length is required");
        }
        if (request.contentLength > MAX_FILE_BYTES) {
            throw new HttpError(413, "file is too large");
        }
        sendContinueIfExpected(request, output);
        File temporary = new File(parent, "." + target.getName()
                + ".liujin-upload-" + Long.toHexString(System.nanoTime()));
        boolean written = false;
        try {
            FileOutputStream fileOutput = new FileOutputStream(temporary);
            try {
                long remaining = request.contentLength;
                byte[] buffer = new byte[16384];
                while (remaining > 0) {
                    int count = input.read(buffer, 0,
                            (int) Math.min(buffer.length, remaining));
                    if (count == -1) {
                        throw new HttpError(400, "upload ended before Content-Length");
                    }
                    fileOutput.write(buffer, 0, count);
                    remaining -= count;
                }
                fileOutput.flush();
            } finally {
                fileOutput.close();
            }
            written = true;
            if (target.exists() && !target.delete()) {
                throw new HttpError(500, "could not replace existing file");
            }
            if (!temporary.renameTo(target)) {
                throw new HttpError(500, "could not finalize uploaded file");
            }
            JSONObject response = new JSONObject();
            response.put("ok", true);
            response.put("path", target.getAbsolutePath());
            response.put("size", target.length());
            sendJson(output, 200, response);
        } finally {
            if (!written || temporary.exists()) {
                // If rename succeeded, temporary no longer exists.
                if (temporary.exists()) {
                    temporary.delete();
                }
            }
        }
    }

    private void deletePath(Request request, BufferedOutputStream output)
            throws Exception {
        requireRemoteControl();
        requireAllFilesAccess();
        String rawPath = request.query.get("path");
        if (rawPath == null || rawPath.trim().isEmpty()) {
            throw new HttpError(400, "path is required");
        }
        File target = resolveShared(rawPath, false);
        if (target.equals(sharedRoot())) {
            throw new HttpError(403, "cannot delete shared storage root");
        }
        if (!target.exists()) {
            throw new HttpError(404, "not found");
        }
        if (target.isDirectory()) {
            String[] children = target.list();
            if (children == null || children.length > 0) {
                throw new HttpError(409, "directory is not empty");
            }
        }
        if (!target.delete()) {
            throw new HttpError(500, "could not delete path");
        }
        JSONObject response = new JSONObject();
        response.put("ok", true);
        response.put("deleted", target.getAbsolutePath());
        sendJson(output, 200, response);
    }

    private void makeDirectory(Request request, BufferedOutputStream output)
            throws Exception {
        requireRemoteControl();
        requireAllFilesAccess();
        String rawPath = request.query.get("path");
        if (rawPath == null || rawPath.trim().isEmpty()) {
            throw new HttpError(400, "path is required");
        }
        File target = resolveShared(rawPath, false);
        if (target.exists()) {
            if (target.isDirectory()) {
                JSONObject response = new JSONObject();
                response.put("ok", true);
                response.put("path", target.getAbsolutePath());
                sendJson(output, 200, response);
                return;
            }
            throw new HttpError(409, "a file already exists at the path");
        }
        if (!target.mkdirs() && !target.isDirectory()) {
            throw new HttpError(500, "could not create directory");
        }
        JSONObject response = new JSONObject();
        response.put("ok", true);
        response.put("path", target.getAbsolutePath());
        sendJson(output, 200, response);
    }

    private void runShell(Request request, BufferedInputStream input,
                          BufferedOutputStream output) throws Exception {
        requireRemoteControl();
        JSONObject body = readJsonBody(request, input, output);
        String command = body.optString("command", "");
        if (command.trim().isEmpty()) {
            throw new HttpError(400, "command is required");
        }
        long timeout = body.optLong("timeoutMs", 20000L);
        timeout = Math.max(1000L, Math.min(120000L, timeout));
        PrivilegedShell.Result result;
        try {
            result = PrivilegedShell.run(context, command, timeout);
        } catch (IOException error) {
            throw new HttpError(503, "no authorized Shizuku or Root command backend");
        }
        JSONObject response = new JSONObject();
        response.put("ok", !result.timedOut);
        response.put("backend", result.backend);
        response.put("exitCode", result.exitCode);
        response.put("timedOut", result.timedOut);
        response.put("truncated", result.truncated);
        response.put("stdout", result.stdout);
        response.put("stderr", result.stderr);
        sendJson(output, result.timedOut ? 504 : 200, response);
    }

    private void postNotification(Request request, BufferedInputStream input,
                                  BufferedOutputStream output) throws Exception {
        requireRemoteControl();
        JSONObject body = readJsonBody(request, input, output);
        String title = body.optString("title", "Liujin Remote");
        String text = body.optString("text", "");
        if (title.length() > 200) {
            title = title.substring(0, 200);
        }
        if (text.length() > 4000) {
            text = text.substring(0, 4000);
        }
        if (text.trim().isEmpty()) {
            throw new HttpError(400, "text is required");
        }
        if (!LanRemoteService.postMessageNotification(context, title, text)) {
            throw new HttpError(503, "notification permission is not granted");
        }
        JSONObject response = new JSONObject();
        response.put("ok", true);
        response.put("posted", true);
        sendJson(output, 200, response);
    }

    private JSONObject readJsonBody(Request request, BufferedInputStream input,
                                    BufferedOutputStream output) throws Exception {
        if (request.contentLength > MAX_JSON_BODY) {
            throw new HttpError(413, "request body is too large");
        }
        if (request.contentLength < 0) {
            throw new HttpError(411, "Content-Length is required");
        }
        sendContinueIfExpected(request, output);
        byte[] bytes = new byte[(int) request.contentLength];
        int offset = 0;
        while (offset < bytes.length) {
            int count = input.read(bytes, offset, bytes.length - offset);
            if (count == -1) {
                throw new HttpError(400, "request ended before Content-Length");
            }
            offset += count;
        }
        try {
            return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (JSONException error) {
            throw new HttpError(400, "invalid JSON body");
        }
    }

    private void sendContinueIfExpected(Request request, BufferedOutputStream output)
            throws IOException {
        if (!request.expectContinue || output == null) {
            return;
        }
        request.expectContinue = false;
        output.write("HTTP/1.1 100 Continue\r\n\r\n"
                .getBytes(StandardCharsets.US_ASCII));
        output.flush();
    }

    private void requireAllFilesAccess() throws HttpError {
        if (!Environment.isExternalStorageManager()) {
            throw new HttpError(403,
                    "All files access is not granted; enable it in Permissions");
        }
    }

    private void requireRemoteControl() throws HttpError {
        if (!LanRemoteConfig.allowControl(context)) {
            throw new HttpError(403, "remote control is disabled");
        }
    }

    private File resolveShared(String rawPath, boolean allowRoot) throws Exception {
        File root = sharedRoot();
        String raw = rawPath == null ? "" : rawPath.trim();
        if (raw.indexOf('\0') >= 0) {
            throw new HttpError(400, "invalid path");
        }
        File candidate;
        if (raw.isEmpty()) {
            if (!allowRoot) {
                throw new HttpError(400, "path is required");
            }
            candidate = root;
        } else {
            File requested = new File(raw.startsWith("/")
                    ? raw : root.getAbsolutePath() + File.separator + raw);
            candidate = requested.getCanonicalFile();
        }
        String rootPath = root.getAbsolutePath();
        String candidatePath = candidate.getAbsolutePath();
        if (!(candidatePath.equals(rootPath)
                || candidatePath.startsWith(rootPath + File.separator))) {
            throw new HttpError(403, "path outside shared storage");
        }
        return candidate;
    }

    private File sharedRoot() throws IOException {
        File root = Environment.getExternalStorageDirectory().getCanonicalFile();
        return root;
    }

    private void sendJson(BufferedOutputStream output, int status, JSONObject body)
            throws IOException {
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        writeHeaders(output, status, "application/json; charset=utf-8", bytes.length);
        output.write(bytes);
    }

    private void sendError(OutputStream output, int status, String message) {
        try {
            JSONObject body = new JSONObject();
            body.put("ok", false);
            body.put("error", message);
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            BufferedOutputStream buffered = output instanceof BufferedOutputStream
                    ? (BufferedOutputStream) output
                    : new BufferedOutputStream(output, 4096);
            writeHeaders(buffered, status, "application/json; charset=utf-8", bytes.length);
            buffered.write(bytes);
            buffered.flush();
        } catch (Exception ignored) {
            // Nothing useful can be sent if the client already disconnected.
        }
    }

    private void writeHeaders(OutputStream output, int status, String contentType,
                              long contentLength) throws IOException {
        String response = "HTTP/1.1 " + status + " " + reason(status) + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + Math.max(0L, contentLength) + "\r\n"
                + "Connection: close\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n\r\n";
        output.write(response.getBytes(StandardCharsets.US_ASCII));
    }

    private static String reason(int status) {
        switch (status) {
            case 200:
                return "OK";
            case 400:
                return "Bad Request";
            case 401:
                return "Unauthorized";
            case 403:
                return "Forbidden";
            case 404:
                return "Not Found";
            case 405:
                return "Method Not Allowed";
            case 409:
                return "Conflict";
            case 411:
                return "Length Required";
            case 413:
                return "Payload Too Large";
            case 431:
                return "Request Header Fields Too Large";
            case 500:
                return "Internal Server Error";
            case 503:
                return "Service Unavailable";
            case 504:
                return "Gateway Timeout";
            default:
                return "Error";
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Already closed.
        }
    }

    private static final class HttpError extends Exception {
        final int status;

        HttpError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private static final class Request {
        String method;
        String path;
        String rawQuery;
        Map<String, String> query = new LinkedHashMap<String, String>();
        Map<String, String> headers = new LinkedHashMap<String, String>();
        long contentLength = -1L;
        boolean expectContinue;

        static Request read(BufferedInputStream input) throws IOException, HttpError {
            String requestLine = readLine(input, LINE_LIMIT);
            if (requestLine == null || requestLine.isEmpty()) {
                throw new HttpError(400, "empty request");
            }
            String[] parts = requestLine.split(" ");
            if (parts.length != 3 || !parts[2].startsWith("HTTP/1.")) {
                throw new HttpError(400, "invalid request line");
            }
            Request request = new Request();
            request.method = parts[0].toUpperCase(Locale.US);
            String target = parts[1];
            int question = target.indexOf('?');
            request.path = question >= 0 ? target.substring(0, question) : target;
            request.rawQuery = question >= 0 ? target.substring(question + 1) : "";
            if (request.path.isEmpty() || request.path.charAt(0) != '/') {
                throw new HttpError(400, "invalid request path");
            }
            int totalHeaderBytes = 0;
            while (true) {
                String line = readLine(input, LINE_LIMIT);
                if (line == null) {
                    throw new HttpError(400, "incomplete headers");
                }
                if (line.isEmpty()) {
                    break;
                }
                totalHeaderBytes += line.length() + 2;
                if (totalHeaderBytes > HEADER_LIMIT) {
                    throw new HttpError(431, "headers are too large");
                }
                int colon = line.indexOf(':');
                if (colon <= 0) {
                    throw new HttpError(400, "invalid header");
                }
                String name = line.substring(0, colon).trim().toLowerCase(Locale.US);
                String value = line.substring(colon + 1).trim();
                request.headers.put(name, value);
            }
            String lengthHeader = request.headers.get("content-length");
            if (lengthHeader != null) {
                try {
                    request.contentLength = Long.parseLong(lengthHeader);
                    if (request.contentLength < 0) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException error) {
                    throw new HttpError(400, "invalid Content-Length");
                }
            }
            String transfer = request.headers.get("transfer-encoding");
            if (transfer != null && !"identity".equalsIgnoreCase(transfer)) {
                throw new HttpError(400, "Transfer-Encoding is not supported");
            }
            String expect = request.headers.get("expect");
            request.expectContinue = expect != null
                    && expect.toLowerCase(Locale.US).contains("100-continue");
            request.query = parseQuery(request.rawQuery);
            return request;
        }

        private static Map<String, String> parseQuery(String query) throws HttpError {
            Map<String, String> result = new LinkedHashMap<String, String>();
            if (query == null || query.isEmpty()) {
                return result;
            }
            String[] pairs = query.split("&");
            for (String pair : pairs) {
                int equals = pair.indexOf('=');
                String key = equals >= 0 ? pair.substring(0, equals) : pair;
                String value = equals >= 0 ? pair.substring(equals + 1) : "";
                try {
                    result.put(URLDecoder.decode(key, "UTF-8"),
                            URLDecoder.decode(value, "UTF-8"));
                } catch (Exception error) {
                    throw new HttpError(400, "invalid query encoding");
                }
            }
            return result;
        }

        private static String readLine(InputStream input, int limit) throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            int value;
            boolean any = false;
            while ((value = input.read()) != -1) {
                any = true;
                if (value == '\n') {
                    break;
                }
                if (value != '\r') {
                    line.write(value);
                    if (line.size() > limit) {
                        throw new IOException("line too long");
                    }
                }
            }
            if (!any) {
                return null;
            }
            return new String(line.toByteArray(), StandardCharsets.ISO_8859_1);
        }
    }
}
