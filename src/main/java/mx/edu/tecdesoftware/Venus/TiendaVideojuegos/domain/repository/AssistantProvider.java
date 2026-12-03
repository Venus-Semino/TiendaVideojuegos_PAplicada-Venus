package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.*;
import java.util.List;
public interface AssistantProvider {
    Plan plan(Request request, List<Product> catalog);
}
