package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.web.controller;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service.AssistantService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.util.Map;
@RestController
@RequestMapping("/assistant/messages")
public class AssistantController {
    private final AssistantService assistant;
    public AssistantController(AssistantService assistant) { this.assistant=assistant; }
    @PostMapping public Reply message(Authentication user,@RequestBody Request input) { return assistant.chat(user.getName(),input); }
    @ExceptionHandler(Failure.class) public ResponseEntity<Map<String,String>> failure(Failure error) {
        return ResponseEntity.status(error.status).body(Map.of("code",error.code,"message",error.getMessage()));
    }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<Map<String,String>> database() { return ResponseEntity.status(503).body(Map.of("code","CATALOG_UNAVAILABLE","message","No se pudo consultar el catálogo. Puedes reintentar.")); }
}
