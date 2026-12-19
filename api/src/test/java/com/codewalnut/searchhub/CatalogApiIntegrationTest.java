package com.codewalnut.searchhub;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.codewalnut.searchhub.auth.UserAccount;
import com.codewalnut.searchhub.catalog.Category;
import com.codewalnut.searchhub.catalog.Product;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CatalogApiIntegrationTest {
    private static final String SECRET = "integration-only-secret-with-more-than-32-bytes";
    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(DockerImageName.parse("mongo:7"));

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("searchhub.seed.enabled", () -> "false");
        registry.add("searchhub.jwt.secret", () -> SECRET);
    }

    @Autowired
    TestRestTemplate http;
    @Autowired
    MongoTemplate mongo;
    @Autowired
    PasswordEncoder encoder;
    @LocalServerPort
    int port;

    @BeforeEach
    void seedIsolatedFixtures() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), Product.class);
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), UserAccount.class);
        mongo.insert(List.of(
                new Product("FIX-001", "Alpha Drill", "alpha drill", Category.TOOLS, 10_000, true),
                new Product("FIX-002", "Alpha Drill", "alpha drill", Category.TOOLS, 12_000, true),
                new Product("FIX-003", "Alpha Driver", "alpha driver", Category.TOOLS, 8_500, true),
                new Product("FIX-004", "Alpha Hidden", "alpha hidden", Category.TOOLS, 4_000, false),
                new Product("FIX-005", "A+B Adapter", "a+b adapter", Category.ELECTRONICS, 2_500, true),
                new Product("FIX-006", "AB Adapter", "ab adapter", Category.ELECTRONICS, 2_000, true),
                new Product("FIX-007", "Alpha Notebook", "alpha notebook", Category.OFFICE, 1_500, true)),
                Product.class);
        mongo.insert(List.of(new UserAccount("viewer", encoder.encode("ViewerDemo123!"), "VIEWER"),
                new UserAccount("admin", encoder.encode("AdminDemo123!"), "ADMIN")), UserAccount.class);
    }

    @Test
    void catalogIndexesExistEvenWhenFixtureSeedIsDisabled() {
        var indexNames = mongo.indexOps(Product.class).getIndexInfo().stream()
                .map(index -> index.getName()).toList();
        assertTrue(indexNames.contains("active_name_id"));
        assertTrue(indexNames.contains("active_category_name_id"));
    }

    @Test
    void loginSearchAndPaginationUseDeterministicActiveFixtures() {
        String token = login("viewer", "ViewerDemo123!");
        var first = request("/api/products/search?q=%20ALPHA%20&category=TOOLS&size=2&page=0", token, HttpMethod.GET,
                null);
        assertEquals(HttpStatus.OK, first.getStatusCode());
        Map<String, Object> page = first.getBody();
        assertEquals(3, ((Number) page.get("total")).intValue());
        assertEquals(List.of("FIX-001", "FIX-002"), ids(page));
        var second = request("/api/products/search?q=alpha&category=TOOLS&size=2&page=1", token, HttpMethod.GET, null);
        assertEquals(List.of("FIX-003"), ids(second.getBody()));
        var literal = request("/api/products/search?q=A%2BB", token, HttpMethod.GET, null);
        assertEquals(List.of("FIX-005"), ids(literal.getBody()));
        var office = request("/api/products/search?q=alpha&category=OFFICE", token, HttpMethod.GET, null);
        assertEquals(List.of("FIX-007"), ids(office.getBody()));
        var regexLiteral = request("/api/products/search?q=%2E%2A", token, HttpMethod.GET, null);
        assertEquals(0, ((Number) regexLiteral.getBody().get("total")).intValue());
        var noResults = request("/api/products/search?q=missing", token, HttpMethod.GET, null);
        assertEquals(0, ((Number) noResults.getBody().get("total")).intValue());
        assertEquals(0, ((Number) noResults.getBody().get("totalPages")).intValue());
        var beyondEnd = request("/api/products/search?q=alpha&category=TOOLS&size=2&page=2", token, HttpMethod.GET,
                null);
        assertEquals(List.of(), ids(beyondEnd.getBody()));
        assertEquals(3, ((Number) beyondEnd.getBody().get("total")).intValue());
    }

    @Test
    void invalidSearchParametersReturnBadRequest() {
        String token = login("viewer", "ViewerDemo123!");
        for (String query : List.of("page=-1", "page=1001", "size=0", "size=101", "size=abc", "category=TO",
                "q=" + "x".repeat(81))) {
            assertEquals(HttpStatus.BAD_REQUEST,
                    request("/api/products/search?" + query, token, HttpMethod.GET, null).getStatusCode(), query);
        }
    }

    @Test
    void genericLoginFailureAndTokenAuthenticationAreEnforced() {
        assertEquals(HttpStatus.UNAUTHORIZED, loginResponse("viewer", "bad").getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, loginResponse("absent", "bad").getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED,
                request("/api/products/search", null, HttpMethod.GET, null).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED,
                request("/api/products/search", "not-a-token", HttpMethod.GET, null).getStatusCode());
        String expired = Jwts.builder().issuer("codewalnut-catalog").subject("viewer").claim("roles", List.of("VIEWER"))
                .issuedAt(Date.from(Instant.now().minusSeconds(120)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        assertEquals(HttpStatus.UNAUTHORIZED,
                request("/api/products/search", expired, HttpMethod.GET, null).getStatusCode());
        String noViewerRole = Jwts.builder().issuer("codewalnut-catalog").subject("auditor")
                .claim("roles", List.of("AUDITOR"))
                .issuedAt(Date.from(Instant.now())).expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        assertEquals(HttpStatus.FORBIDDEN,
                request("/api/products/search", noViewerRole, HttpMethod.GET, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN,
                request("/api/products/FIX-001/visibility", login("viewer", "ViewerDemo123!"),
                        HttpMethod.PATCH, Map.of("active", false)).getStatusCode());
    }

    @Test
    void adminCanHideUnhideAndUnknownIdsAreNotFound() {
        String admin = login("admin", "AdminDemo123!");
        assertEquals(HttpStatus.NO_CONTENT, request("/api/products/FIX-001/visibility", admin, HttpMethod.PATCH,
                Map.of("active", false)).getStatusCode());
        var hidden = request("/api/products/search?q=alpha&category=TOOLS", login("viewer", "ViewerDemo123!"),
                HttpMethod.GET, null);
        assertEquals(List.of("FIX-002", "FIX-003"), ids(hidden.getBody()));
        assertEquals(HttpStatus.NO_CONTENT, request("/api/products/FIX-001/visibility", admin, HttpMethod.PATCH,
                Map.of("active", true)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, request("/api/products/UNKNOWN/visibility", admin, HttpMethod.PATCH,
                Map.of("active", false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, request("/api/products/FIX-001/visibility", admin, HttpMethod.PATCH,
                Map.of("active", "false")).getStatusCode());
    }

    private String login(String username, String password) {
        var response = loginResponse(username, password);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().containsKey("accessToken"));
        assertEquals(username.equals("admin") ? "ADMIN" : "VIEWER", response.getBody().get("role"));
        return (String) response.getBody().get("accessToken");
    }

    private org.springframework.http.ResponseEntity<Map<String, Object>> loginResponse(String username,
            String password) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(url("/api/auth/login"), HttpMethod.POST,
                new HttpEntity<>(Map.of("username", username, "password", password), headers),
                new ParameterizedTypeReference<>() {
                });
    }

    private org.springframework.http.ResponseEntity<Map<String, Object>> request(String path, String token,
            HttpMethod method, Object body) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null)
            headers.setBearerAuth(token);
        return http.exchange(url(path), method, new HttpEntity<>(body, headers), new ParameterizedTypeReference<>() {
        });
    }

    @SuppressWarnings("unchecked")
    private List<String> ids(Map<String, Object> body) {
        return ((List<Map<String, Object>>) body.get("items")).stream().map(item -> (String) item.get("id")).toList();
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
