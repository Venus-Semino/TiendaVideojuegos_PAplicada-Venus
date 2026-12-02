package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.persistence.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "videojuegos")
public class Videojuego {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer idVideojuego;

    @Column(name = "titulo")
    private String titulo;

    @Column(nullable = false, columnDefinition = "NUMERIC(10,2)")
    private Double precio;

    @ManyToOne
    @JoinColumn(name = "consola_id", nullable = false)
    private Consola consola;

    @Column(name = "stock", nullable = false, columnDefinition = "integer default 0")
    private Integer stock = 0;

    @Column(name = "categoria", nullable = false, length = 120, columnDefinition = "varchar(120) default 'Sin clasificar'")
    private String categoria = "Sin clasificar";

    public Integer getStock() { return stock; }
    public void setStock(Integer stock) { this.stock = stock; }
    public String getCategoria() { return categoria; }
    public void setCategoria(String categoria) { this.categoria = categoria; }

    @Column(name = "image_url", length = 2048)
    private String imageUrl;

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    // Getters y Setters
    public Integer getId() { return idVideojuego; }
    public void setId(Integer id) { this.idVideojuego = id; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public Double getPrecio() { return precio; }
    public void setPrecio(Double precio) { this.precio = precio; }

    public Consola getConsola() { return consola; }
    public void setConsola(Consola consola) { this.consola = consola; }
}