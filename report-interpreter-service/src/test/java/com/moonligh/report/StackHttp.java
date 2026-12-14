package com.moonligh.report;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.moonligh.consult.security.AuthTokens;

/**
 * 对已启动的本机端口发真实 HTTP。不走 MockMvc。
 */
final class StackHttp {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String origin;

    StackHttp(int port) {
        this.origin = "http://127.0.0.1:" + port;
    }

    JsonNode get(String path, String account) throws Exception {
        return read(send("GET", path, account, null, null, null, null, null));
    }

    JsonNode post(String path, String account, String token, String idempotencyKey, String json) throws Exception {
        byte[] body = json == null ? new byte[0] : json.getBytes(StandardCharsets.UTF_8);
        return read(send("POST", path, account, token, idempotencyKey, "application/json", null, body));
    }

    String getText(String path, String account, String accept, String lastEventId) throws Exception {
        // java.net.http 会丢掉 Last-Event-ID。这条用 URL 连接，头才能到达服务。
        var connection = (java.net.HttpURLConnection) URI.create(origin + path).toURL().openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(60_000);
        if (account != null) {
            connection.setRequestProperty(AuthTokens.ACCOUNT_HEADER, account);
        }
        if (accept != null) {
            connection.setRequestProperty("Accept", accept);
        }
        if (lastEventId != null) {
            connection.setRequestProperty("Last-Event-ID", lastEventId);
        }
        try (var in = connection.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    JsonNode upload(String path, String account, String idempotencyKey, List<Field> fields,
            String fileName, String contentType, byte[] file) throws Exception {
        String boundary = "----stack" + UUID.randomUUID();
        byte[] body = multipart(boundary, fields, fileName, contentType, file);
        return read(send("POST", path, account, null, idempotencyKey,
                "multipart/form-data; boundary=" + boundary, null, body));
    }

    private JsonNode read(Raw raw) throws Exception {
        return ReportTestSupport.JSON.readTree(raw.body());
    }

    private Raw send(String method, String path, String account, String token, String idempotencyKey,
            String contentType, String accept, byte[] body) throws Exception {
        return send(method, path, account, token, idempotencyKey, contentType, accept, body, null);
    }

    private Raw send(String method, String path, String account, String token, String idempotencyKey,
            String contentType, String accept, byte[] body, String lastEventId) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(origin + path))
                .timeout(Duration.ofSeconds(60));
        if (account != null) {
            builder.header(AuthTokens.ACCOUNT_HEADER, account);
        }
        if (token != null) {
            builder.header(AuthTokens.INTERNAL_HEADER, token);
        }
        if (idempotencyKey != null) {
            builder.header("Idempotency-Key", idempotencyKey);
        }
        if (accept != null) {
            builder.header("Accept", accept);
        }
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        if ("GET".equals(method)) {
            builder.GET();
        } else {
            builder.POST(HttpRequest.BodyPublishers.ofByteArray(body == null ? new byte[0] : body));
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new Raw(response.statusCode(), response.body());
    }

    private static byte[] multipart(String boundary, List<Field> fields, String fileName, String contentType, byte[] file)
            throws Exception {
        var out = new java.io.ByteArrayOutputStream();
        for (Field field : fields) {
            if (field.value == null) {
                continue;
            }
            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"" + field.name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(field.value.getBytes(StandardCharsets.UTF_8));
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(file);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    record Field(String name, String value) {
    }

    private record Raw(int status, String body) {
    }

    static List<Field> fields(String patientId, String name, String reportType) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("patientId", patientId));
        fields.add(new Field("expectedPatientName", name));
        fields.add(new Field("reportType", reportType));
        return fields;
    }
}
