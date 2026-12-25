package com.wissen.product.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.wissen.product.support.ApiTest;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** A real server, so that the real cookies and the anti-forgery value are used. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SignInOverHttpTest extends ApiTest {

    @LocalServerPort
    private int port;

    private HttpResponse<String> send(HttpRequest.Builder request, String path)
            throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.uri(URI.create("http://localhost:" + port + path)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }

    private static String cookie(HttpResponse<String> answer, String name) {
        List<String> set = answer.headers().allValues("Set-Cookie");
        return set.stream().filter(line -> line.startsWith(name + "=")).findFirst().orElseThrow();
    }

    private static String pair(String cookie) {
        return cookie.substring(0, cookie.indexOf(';'));
    }

    @Test
    void theCookiesAreForHttpsOnlyAndTheFormSignsIn() throws IOException, InterruptedException {
        HttpResponse<String> first = send(HttpRequest.newBuilder(), "/api/me");
        assertThat(first.statusCode()).isEqualTo(401);
        String token = cookie(first, "XSRF-TOKEN");
        assertThat(token).contains("Secure", "SameSite=Strict");
        String value = pair(token).substring("XSRF-TOKEN=".length());

        String form = "email=" + URLEncoder.encode(MANAGER_EMAIL, StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(PASSWORD, StandardCharsets.UTF_8);
        HttpResponse<String> signedIn = send(HttpRequest.newBuilder()
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", pair(token))
                .header("X-XSRF-TOKEN", value)
                .POST(HttpRequest.BodyPublishers.ofString(form)), "/api/sign-in");
        assertThat(signedIn.statusCode()).isEqualTo(200);
        String session = cookie(signedIn, "JSESSIONID");
        assertThat(session).contains("Secure", "HttpOnly", "SameSite=Strict");

        String both = pair(session) + "; " + pair(token);
        assertThat(send(HttpRequest.newBuilder().header("Cookie", both), "/api/me").body())
                .contains("\"manager\"");

        HttpResponse<String> signedOut = send(HttpRequest.newBuilder()
                .header("Cookie", both)
                .header("X-XSRF-TOKEN", value)
                .POST(HttpRequest.BodyPublishers.noBody()), "/api/sign-out");
        assertThat(signedOut.statusCode()).isEqualTo(200);
        assertThat(cookie(signedOut, "JSESSIONID")).startsWith("JSESSIONID=;");
        assertThat(send(HttpRequest.newBuilder().header("Cookie", both), "/api/me").statusCode())
                .isEqualTo(401);
    }
}
