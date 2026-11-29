package com.investlab.identity.api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.assertj.core.api.Assertions.assertThat;

/** MockMvc에 없는 실제 Tomcat ERROR 재디스패치까지 검증합니다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "investlab.jwt.secret-base64=dGVzdC1vbmx5LWtleS1ub3QtZm9yLXByb2R1Y3Rpb24=")
@ActiveProfiles("local")
class SignupHttpTests {
    @LocalServerPort int port;

    @Test void realServerPreservesValidationAndSecurityStatusCodes() throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            assertThat(post(client, "/api/v1/auth/signup", "application/json").statusCode()).isEqualTo(400);
            assertThat(post(client, "/api/v1/auth/signup", "text/plain").statusCode()).isEqualTo(403);
            assertThat(post(client, "/api/v1/auth/refresh", "application/json").statusCode()).isEqualTo(403);
            assertThat(post(client, "/api/v1/auth/logout", "application/json").statusCode()).isEqualTo(403);
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/accounts")).GET().build();
            assertThat(client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        }
    }

    private HttpResponse<String> post(HttpClient client, String path, String contentType) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", contentType).POST(HttpRequest.BodyPublishers.ofString("{}")).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
