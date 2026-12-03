package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.infrastructure;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.*;
import org.junit.jupiter.api.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.util.*;
import java.nio.charset.StandardCharsets;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
class GeminiAssistantProviderTest {
    HttpServer server;int delay=0;int status;String response,request,key;GeminiAssistantProvider provider;
    final JsonMapper json=JsonMapper.builder().build();
    @BeforeEach void start() throws Exception {status=200;server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/gemini",exchange -> {if(delay>0)try{Thread.sleep(delay);}catch(InterruptedException e){Thread.currentThread().interrupt();}request=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);key=exchange.getRequestHeaders().getFirst("x-goog-api-key");var bytes=response.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();
        provider=new GeminiAssistantProvider(HttpClient.newHttpClient(),"test-key",URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/gemini"));}
    @AfterEach void stop(){server.stop(0);}
    @Test void sendsStructuredRequestWithoutCredentialsInBody(){String plan="{\"intent\":\"clarify\",\"productIds\":[],\"maxPrice\":null,\"platform\":null,\"category\":null,\"name\":null,\"onlyAvailable\":true}";
        response=json.writeValueAsString(Map.of("candidates",List.of(Map.of("finishReason","STOP","content",Map.of("parts",List.of(Map.of("text",plan)))))));
        assertEquals("clarify",provider.plan(new Request("aventura",List.of()),List.of()).intent());assertEquals("test-key",key);assertFalse(request.contains("test-key"));assertTrue(request.contains("responseSchema"));assertFalse(request.contains("tools"));}
    @Test void quotaReportedWithoutLeakingProviderBody(){status=429;response="secret upstream diagnostic";var e=assertThrows(Failure.class,()->provider.plan(new Request("aventura",List.of()),List.of()));assertEquals(429,e.status);assertFalse(e.getMessage().contains("secret"));}
    @Test void badJsonAndBlockedResponsesRejected(){for(String invalid:List.of("not json","{}","{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}")){response=invalid;assertEquals(502,assertThrows(Failure.class,()->provider.plan(new Request("aventura",List.of()),List.of())).status);}}
    @Test void missingKeyAndUnavailableProviderNeverFabricateAnswer(){status=503;response="unavailable";assertEquals(503,assertThrows(Failure.class,()->provider.plan(new Request("aventura",List.of()),List.of())).status);
        var missing=new GeminiAssistantProvider(HttpClient.newHttpClient(),null,URI.create("http://127.0.0.1:1"));assertEquals("NOT_CONFIGURED",assertThrows(Failure.class,()->missing.plan(new Request("aventura",List.of()),List.of())).code);}
    @Test void timeoutIsBounded(){delay=500;response="{}";var slow=new GeminiAssistantProvider(HttpClient.newHttpClient(),"test",URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/gemini"),java.time.Duration.ofMillis(100));
        assertEquals(504,assertThrows(Failure.class,()->slow.plan(new Request("aventura",List.of()),List.of())).status);}

}
