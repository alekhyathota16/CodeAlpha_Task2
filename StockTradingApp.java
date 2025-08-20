import java.time.LocalDate;
import java.util.*;

// Represents a Stock
class Stock {
    private String symbol;
    private String name;
    private double currentPrice;

    public Stock(String symbol, String name, double currentPrice) {
        this.symbol = symbol;
        this.name = name;
        this.currentPrice = currentPrice;
    }

    public String getSymbol() { return symbol; }
    public String getName() { return name; }
    public double getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(double price) { this.currentPrice = price; }

    @Override
    public String toString() {
        return symbol + " (" + name + ") - $" + currentPrice;
    }
}

// Represents a Transaction
class Transaction {
    enum Type { BUY, SELL }
    private LocalDate date;
    private Stock stock;
    private int quantity;
    private double price;
    private Type type;

    public Transaction(LocalDate date, Stock stock, int quantity, double price, Type type) {
        this.date = date;
        this.stock = stock;
        this.quantity = quantity;
        this.price = price;
        this.type = type;
    }

    public LocalDate getDate() { return date; }
    public Stock getStock() { return stock; }
    public int getQuantity() { return quantity; }
    public double getPrice() { return price; }
    public Type getType() { return type; }

    @Override
    public String toString() {
        return date + " - " + type + " " + quantity + " shares of " 
               + stock.getSymbol() + " @ $" + price;
    }
}

// Represents a Portfolio (holdings + transactions)
class Portfolio {
    private Map<Stock, Integer> holdings = new HashMap<>();
    private List<Transaction> transactions = new ArrayList<>();
    private double cashBalance;

    public Portfolio(double initialCash) {
        this.cashBalance = initialCash;
    }

    public void buyStock(Stock stock, int quantity) {
        double cost = stock.getCurrentPrice() * quantity;
        if (cashBalance >= cost) {
            cashBalance -= cost;
            holdings.put(stock, holdings.getOrDefault(stock, 0) + quantity);
            transactions.add(new Transaction(LocalDate.now(), stock, quantity, stock.getCurrentPrice(), Transaction.Type.BUY));
            System.out.println("Bought " + quantity + " shares of " + stock.getSymbol());
        } else {
            System.out.println("Not enough cash to buy " + stock.getSymbol());
        }
    }

    public void sellStock(Stock stock, int quantity) {
        int owned = holdings.getOrDefault(stock, 0);
        if (owned >= quantity) {
            double revenue = stock.getCurrentPrice() * quantity;
            cashBalance += revenue;
            holdings.put(stock, owned - quantity);
            transactions.add(new Transaction(LocalDate.now(), stock, quantity, stock.getCurrentPrice(), Transaction.Type.SELL));
            System.out.println("Sold " + quantity + " shares of " + stock.getSymbol());
        } else {
            System.out.println("Not enough shares to sell of " + stock.getSymbol());
        }
    }

    public double getPortfolioValue() {
        double value = cashBalance;
        for (Map.Entry<Stock, Integer> entry : holdings.entrySet()) {
            value += entry.getKey().getCurrentPrice() * entry.getValue();
        }
        return value;
    }

    public void showHoldings() {
        System.out.println("\n--- Portfolio Holdings ---");
        for (Map.Entry<Stock, Integer> entry : holdings.entrySet()) {
            System.out.println(entry.getKey().getSymbol() + " : " + entry.getValue() + " shares");
        }
        System.out.println("Cash Balance: $" + cashBalance);
        System.out.println("Total Portfolio Value: $" + getPortfolioValue());
    }

    public void showTransactions() {
        System.out.println("\n--- Transaction History ---");
        for (Transaction t : transactions) {
            System.out.println(t);
        }
    }
}

// Represents a User
class User {
    private String name;
    private Portfolio portfolio;

    public User(String name, double initialCash) {
        this.name = name;
        this.portfolio = new Portfolio(initialCash);
    }

    public String getName() { return name; }
    public Portfolio getPortfolio() { return portfolio; }
}

// Main class to simulate
public class StockTradingApp {
    public static void main(String[] args) {
        // Create stocks
        Stock apple = new Stock("AAPL", "Apple Inc.", 175.0);
        Stock microsoft = new Stock("MSFT", "Microsoft Corp.", 340.0);

        // Create user
        User user = new User("Alice", 10000.0);

        // Perform transactions
        user.getPortfolio().buyStock(apple, 20);   // Buy 20 Apple shares
        user.getPortfolio().buyStock(microsoft, 10); // Buy 10 Microsoft shares
        user.getPortfolio().sellStock(apple, 5);   // Sell 5 Apple shares

        // Update stock prices
        apple.setCurrentPrice(180.0);
        microsoft.setCurrentPrice(350.0);

        // Show portfolio summary
        user.getPortfolio().showHoldings();

        // Show transaction history
        user.getPortfolio().showTransactions();
    }
}

