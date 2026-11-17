package com.ingsis.snippetManager.intermediate.azureStorageConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/** The engine reads and writes snippet code in the asset service. */
class AssetServiceTest {

    private final RestTemplate rest = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
    private final AssetService assets = new AssetService("http://asset/v1/asset", rest);
    private final UUID id = UUID.randomUUID();
    private final String url = "http://asset/v1/asset/snippets/" + id;

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void readsTheCodeForwardingTheCorrelationId() {
        MDC.put("correlationId", "abc");
        server.expect(requestTo(url))
                .andExpect(header("X-Correlation-Id", "abc"))
                .andRespond(withSuccess("println(1);", MediaType.TEXT_PLAIN));
        assertEquals("println(1);", assets.getSnippet(id).getBody());
    }

    @Test
    void reportsAMissingSnippetOrAFailure() {
        server.expect(requestTo(url)).andRespond(withResourceNotFound());
        assertEquals(HttpStatus.NOT_FOUND, assets.getSnippet(id).getStatusCode());
        server.reset();
        server.expect(requestTo(url)).andRespond(withServerError());
        assertEquals(HttpStatus.BAD_REQUEST, assets.getSnippet(id).getStatusCode());
    }

    @Test
    void writesTheCode() {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.PUT)).andRespond(withSuccess());
        assertEquals(id, assets.saveSnippet(id, "println(1);").getBody());
        server.reset();
        server.expect(requestTo(url)).andRespond(withResourceNotFound());
        assertEquals(HttpStatus.NOT_FOUND, assets.saveSnippet(id, "x").getStatusCode());
        server.reset();
        server.expect(requestTo(url)).andRespond(withServerError());
        assertEquals(HttpStatus.BAD_REQUEST, assets.saveSnippet(id, "x").getStatusCode());
    }
}
