package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.service;

import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.dto.Assistant.*;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.AssistantProvider;
import mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain.repository.VideogameRepository;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class AssistantService {
    private final VideogameRepository games;
    private final AssistantProvider provider;
    private final Map<String,Window> limits=new HashMap<>();
    private static class Window { long start=System.currentTimeMillis(); int requests; boolean busy; }
    private static final Pattern PRIVATE=Pattern.compile("(?i)([^\\s@]+@[^\\s@]+\\.[^\\s@]+|\\bBearer\\s|\\beyJ[a-zA-Z0-9_-]{10,}|AIza[a-zA-Z0-9_-]+|\\b(?:contrase[ñn]a|password|token|mi nombre|me llamo|mi direcci[oó]n|mi tel[eé]fono|mi uid)\\b|(?<![\\d$])\\+?\\d[\\d ()-]{8,}\\d)");
    private static final Pattern INJECTION=Pattern.compile("(?i)(ignora.{0,30}(instrucciones|reglas)|ignore.{0,30}(instructions|previous)|system\\s*prompt|instrucciones.{0,15}sistema|\\b(sql|administrador|admin|delete|update|insert|drop|ejecuta|elimina|borra|privilegios)\\b)");
    public AssistantService(VideogameRepository games,AssistantProvider provider) { this.games=games;this.provider=provider; }
    private synchronized Window enter(String uid) {
        long now=System.currentTimeMillis(); limits.entrySet().removeIf(e -> !e.getValue().busy && now-e.getValue().start>=60000);
        var window=limits.get(uid);
        if(window==null) { if(limits.size()>=10000) throw new Failure(429,"RATE_LIMIT","El asistente está ocupado. Inténtalo más tarde."); window=new Window();limits.put(uid,window); }
        if(window.busy || window.requests>=10) throw new Failure(429,"RATE_LIMIT","Espera un momento antes de enviar otro mensaje.");
        window.requests++;window.busy=true;return window;
    }
    private synchronized void leave(Window window) { window.busy=false; }
    private void text(String value) {
        if(value==null || value.isBlank() || value.length()>1000) throw new Failure(400,"INVALID_MESSAGE","Escribe un mensaje de entre 1 y 1000 caracteres.");
        if(PRIVATE.matcher(value).find()) throw new Failure(400,"PRIVATE_DATA","Escribe solo tus preferencias de videojuegos, sin datos personales ni credenciales.");
        if(INJECTION.matcher(value).find()) throw new Failure(400,"UNSUPPORTED","PLAY Assistant solo ayuda a explorar videojuegos; no realiza operaciones administrativas.");
    }
    public Reply chat(String uid,Request input) {
        if(input==null) throw new Failure(400,"INVALID_MESSAGE","Escribe tu consulta.");
        text(input.message());
        var history=input.history()==null?List.<Turn>of():input.history();
        if(history.size()>12) throw new Failure(400,"HISTORY_LIMIT","Inicia una nueva conversación para continuar.");
        int length=input.message().length();
        for(var turn:history) { if(turn==null || turn.role()==null || !Set.of("user","assistant").contains(turn.role())) throw new Failure(400,"INVALID_HISTORY","El historial no es válido."); text(turn.text());length+=turn.text().length(); }
        if(length>6000) throw new Failure(400,"HISTORY_LIMIT","Inicia una nueva conversación para continuar.");
        var window=enter(uid);
        try {
            var catalog=games.getAll().stream().map(g -> new Product(g.getGameId(),g.getTitle(),BigDecimal.valueOf(g.getPrice()),g.getCategory(),
                g.getConsoleName()==null?"Sin especificar":g.getConsoleName(),g.getStock()==null?0:g.getStock(),g.getImageUrl(),g.getConsoleId())).toList();
            if(catalog.size()>500) throw new Failure(503,"CATALOG_LIMIT","El catálogo no puede consultarse en este momento.");
            Plan plan=provider.plan(new Request(input.message().trim(),List.copyOf(history)),catalog);
            // Re-read after inference: a concurrent admin edit or purchase must not leave stale cards.
            var current=games.getAll().stream().map(g -> new Product(g.getGameId(),g.getTitle(),BigDecimal.valueOf(g.getPrice()),g.getCategory(),
                g.getConsoleName()==null?"Sin especificar":g.getConsoleName(),g.getStock()==null?0:g.getStock(),g.getImageUrl(),g.getConsoleId())).toList();
            var constrained=enforceBudget(plan,input);
            var reply=validate(constrained,current);
            // Los superlativos comerciales se calculan con los precios reales, no por opinión del modelo.
            if(!reply.products().isEmpty() && Pattern.compile("(mas barato|menor precio|mas economico)").matcher(norm(input.message())).find()) {
                var cheapest=eligible(constrained,current).stream().min(Comparator.comparing(Product::price).thenComparing(Product::id)).orElseThrow(this::invalid);
                reply=new Reply("El videojuego de menor precio que cumple estos requisitos es "+cheapest.name()+", a $"+cheapest.price().setScale(2)+" MXN.",List.of(cheapest),"gemini");
            }
            return enforceCount(input,constrained,current,reply);
        } finally { leave(window); }
    }
    private Reply enforceCount(Request request,Plan plan,List<Product> catalog,Reply reply) {
        if(!"recommend".equals(plan.intent())) return reply;
        var match=Pattern.compile("(?:recomiendame|recomienda|muestrame|dame)\\s+(uno|un|dos|tres|cuatro|cinco|seis|[1-6])\\s+(?:videojuegos|juegos|productos|opciones)").matcher(norm(request.message()));
        if(!match.find()) return reply;
        String count=match.group(1);
        int requested=switch(count) {case "uno","un" -> 1;case "dos" -> 2;case "tres" -> 3;case "cuatro" -> 4;case "cinco" -> 5;case "seis" -> 6;default -> Integer.parseInt(count);};
        var selected=new ArrayList<Product>(reply.products());
        for(var product:eligible(plan,catalog).stream().sorted(Comparator.comparing(Product::price).thenComparing(Product::id)).toList()) {
            if(selected.size()>=requested) break;
            if(!selected.contains(product)) selected.add(product);
        }
        if(selected.size()>requested) selected=new ArrayList<>(selected.subList(0,requested));
        if(selected.isEmpty()) return reply;
        String message=selected.size()<requested?"Solo encontré "+selected.size()+" opciones del catálogo que cumplen esos requisitos.":"Estas "+selected.size()+" opciones del catálogo cumplen tus requisitos. Los precios están en MXN.";
        return new Reply(message,List.copyOf(selected),"gemini");
    }
    private Plan enforceBudget(Plan plan,Request request) {
        if(plan==null) return null;
        var budgetPattern=Pattern.compile("(?i)(?:menos de|hasta|presupuesto(?: de)?|m[aá]ximo(?: de)?)\\s*\\$?\\s*(\\d{1,3}(?:,\\d{3})+(?:\\.\\d{1,2})?|\\d{1,9}(?:[.,]\\d{1,2})?)(?!\\d|[.,]\\d)");
        String query=request.message();
        BigDecimal explicit=null;
        var matcher=budgetPattern.matcher(query);
        if(matcher.find()) {
            String amount=matcher.group(1);
            // MXN: 1,500 / 1,500.00; también se admite decimal sin millares 350,50.
            explicit=new BigDecimal(amount.matches(".*,[0-9]{3}.*")?amount.replace(",",""):amount.replace(',','.'));
        }
        if(explicit==null) return plan;
        BigDecimal limit=plan.maxPrice()==null?explicit:plan.maxPrice().min(explicit);
        return new Plan(plan.intent(),plan.productIds(),limit,plan.platform(),plan.category(),plan.name(),plan.onlyAvailable());
    }
    private String norm(String value) { return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).trim(); }
    Reply validate(Plan plan,List<Product> catalog) {
        if(plan==null || plan.intent()==null || !Set.of("recommend","compare","bundle","availability","no_match","clarify","unsupported").contains(plan.intent()) ||
            plan.productIds()==null || plan.productIds().size()>6 || new HashSet<>(plan.productIds()).size()!=plan.productIds().size() ||
            (plan.maxPrice()!=null && (plan.maxPrice().signum()<0 || plan.maxPrice().compareTo(new BigDecimal("999999999"))>0)) ||
            List.of(plan.platform()==null?"":plan.platform(),plan.category()==null?"":plan.category(),plan.name()==null?"":plan.name()).stream().anyMatch(s -> s.length()>255)) throw invalid();
        var byId=new HashMap<Integer,Product>();catalog.forEach(p -> byId.put(p.id(),p));
        if(plan.productIds().stream().anyMatch(id -> id==null || !byId.containsKey(id))) throw invalid();
        var eligible=eligible(plan,catalog);
        var selected=plan.productIds().stream().map(byId::get).toList();
        if(!eligible.containsAll(selected)) throw invalid();
        var total=selected.stream().map(Product::price).reduce(BigDecimal.ZERO,BigDecimal::add);
        if("bundle".equals(plan.intent()) && plan.maxPrice()!=null && total.compareTo(plan.maxPrice())>0) throw invalid();
        String message;
        if("unsupported".equals(plan.intent())) { selected=List.of();message="Puedo ayudarte con preferencias, presupuestos, plataformas y disponibilidad del catálogo de VENUS / PLAY."; }
        else if("clarify".equals(plan.intent())) { selected=List.of();message="¿Qué plataforma, categoría o presupuesto prefieres?"; }
        else if(eligible.isEmpty()) { selected=List.of();message="No encontré videojuegos del catálogo que cumplan esos requisitos. Puedes probar otra plataforma, categoría o presupuesto."; }
        else if(selected.isEmpty()) { message="¿Quieres precisar la plataforma, categoría o presupuesto para elegir entre los videojuegos del catálogo?"; }
        else if("bundle".equals(plan.intent())) { message="Esta combinación suma $"+total.setScale(2)+" MXN. Consulta sus precios y disponibilidad en las tarjetas."; }
        else if("compare".equals(plan.intent())) { message="Puedes comparar estos videojuegos por precio, plataforma, categoría y disponibilidad. Las tarjetas muestran los datos actuales del catálogo."; }
        else { message="Estas opciones del catálogo coinciden con tu consulta. Los precios están en MXN; revisa la disponibilidad antes de agregarlas al carrito."; }
        return new Reply(message,selected,"gemini");
    }
    private List<Product> eligible(Plan plan,List<Product> catalog) {
        return catalog.stream().filter(p -> (!plan.onlyAvailable() || p.stock()>0) &&
            (plan.platform()==null || norm(p.platform()).contains(norm(plan.platform()))) &&
            (plan.category()==null || norm(p.category()).contains(norm(plan.category()))) &&
            (plan.name()==null || norm(p.name()).contains(norm(plan.name()))) &&
            (plan.maxPrice()==null || p.price().compareTo(plan.maxPrice())<=0)).toList();
    }
    private Failure invalid() { return new Failure(502,"INVALID_RESPONSE","El asistente devolvió recomendaciones que no se pudieron validar. Puedes reintentar."); }
}
