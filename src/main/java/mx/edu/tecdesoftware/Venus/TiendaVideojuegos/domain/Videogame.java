package mx.edu.tecdesoftware.Venus.TiendaVideojuegos.domain;

public class Videogame {
    private Integer gameId;
    private String title;
    private Double price;
    private Integer consoleId;

    private Integer stock = 0;
    private String category = "Sin clasificar";

    public Integer getStock() { return stock; }
    public void setStock(Integer stock) { this.stock = stock; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    private String imageUrl;
    private String consoleName;

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getConsoleName() { return consoleName; }
    public void setConsoleName(String consoleName) { this.consoleName = consoleName; }

    // GETTERS AND SETTERS


    public Integer getGameId() { return gameId; }

    public void setGameId(Integer gameId) { this.gameId = gameId; }

    public String getTitle() { return title; }

    public void setTitle(String title) { this.title = title; }

    public Double getPrice() { return price; }

    public void setPrice(Double price) { this.price = price; }

    public Integer getConsoleId() { return consoleId; }

    public void setConsoleId(Integer consoleId) { this.consoleId = consoleId; }
}