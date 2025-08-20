import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Single-file demo to track portfolio performance over time.
 * - Record transactions (BUY, SELL, CASH_DEPOSIT, CASH_WITHDRAW)
 * - Provide daily portfolio values using a PriceProvider
 * - Compute total return, CAGR, daily returns, and annualized volatility
 */
public class PortfolioPerformanceTracker {

    // -- Domain classes --

    enum TxType { BUY, SELL, CASH_DEPOSIT, CASH_WITHDRAW }

    static class Transaction {
        LocalDate date;
        TxType type;
        String symbol;         // null for cash tx
        BigDecimal quantity;   // positive for buy, negative for sell (or use type)
        BigDecimal price;      // per-share price (null for pure cash tx)
        BigDecimal cashAmount; // cash moved (for cash tx) or computed for buy/sell

        public Transaction(LocalDate date, TxType type, String symbol,
                           BigDecimal quantity, BigDecimal price, BigDecimal cashAmount) {
            this.date = date;
            this.type = type;
            this.symbol = symbol;
            this.quantity = quantity == null ? BigDecimal.ZERO : quantity;
            this.price = price;
            this.cashAmount = cashAmount == null ? BigDecimal.ZERO : cashAmount;
        }
    }

    interface PriceProvider {
        /** Return price for symbol on date, or null if not available */
        BigDecimal getPrice(LocalDate date, String symbol);
    }

    // Simple map-based price provider for demo
    static class MapPriceProvider implements PriceProvider {
        private final Map<LocalDate, Map<String, BigDecimal>> prices = new HashMap<>();
        public void put(LocalDate date, String symbol, BigDecimal price) {
            prices.computeIfAbsent(date, d -> new HashMap<>()).put(symbol, price);
        }
        @Override
        public BigDecimal getPrice(LocalDate date, String symbol) {
            Map<String, BigDecimal> m = prices.get(date);
            if (m == null) return null;
            return m.get(symbol);
        }
    }

    // -- Portfolio class --

    static class Portfolio {
        private final List<Transaction> txs = new ArrayList<>();
        private final RoundingMode RM = RoundingMode.HALF_UP;

        public void addTransaction(Transaction t) {
            txs.add(t);
            txs.sort(Comparator.comparing(a -> a.date));
        }

        /** Holdings (symbol -> quantity) as of end of 'date' (inclusive) */
        public Map<String, BigDecimal> getHoldings(LocalDate date) {
            Map<String, BigDecimal> holdings = new HashMap<>();
            for (Transaction t : txs) {
                if (!t.date.isAfter(date)) {
                    if (t.symbol != null) {
                        BigDecimal q = holdings.getOrDefault(t.symbol, BigDecimal.ZERO);
                        if (t.type == TxType.BUY) {
                            q = q.add(t.quantity);
                        } else if (t.type == TxType.SELL) {
                            q = q.subtract(t.quantity);
                        }
                        holdings.put(t.symbol, q);
                    }
                }
            }
            // remove zero quantities
            holdings.entrySet().removeIf(e -> e.getValue().compareTo(BigDecimal.ZERO) == 0);
            return holdings;
        }

        /** Cash balance as of end of 'date' (inclusive) */
        public BigDecimal getCashBalance(LocalDate date) {
            BigDecimal cash = BigDecimal.ZERO;
            for (Transaction t : txs) {
                if (!t.date.isAfter(date)) {
                    switch (t.type) {
                        case CASH_DEPOSIT -> cash = cash.add(t.cashAmount);
                        case CASH_WITHDRAW -> cash = cash.subtract(t.cashAmount);
                        case BUY -> cash = cash.subtract(t.price.multiply(t.quantity));
                        case SELL -> cash = cash.add(t.price.multiply(t.quantity));
                    }
                }
            }
            return cash.setScale(2, RM);
        }

        /** Portfolio market value on a given date (cash + market value of holdings).
         *  If a price for a symbol is missing on that date, treat its value as zero (or throw).
         */
        public BigDecimal getPortfolioValue(LocalDate date, PriceProvider priceProvider) {
            BigDecimal total = getCashBalance(date);
            Map<String, BigDecimal> holdings = getHoldings(date);
            for (var e : holdings.entrySet()) {
                BigDecimal px = priceProvider.getPrice(date, e.getKey());
                if (px != null) {
                    total = total.add(px.multiply(e.getValue()));
                } // else price missing -> skip (assumed 0)
            }
            return total.setScale(2, RM);
        }

        /** Produce a time series (date -> value) between start..end inclusive using daily granularity */
        public SortedMap<LocalDate, BigDecimal> getValueTimeSeries(LocalDate start, LocalDate end, PriceProvider priceProvider) {
            SortedMap<LocalDate, BigDecimal> series = new TreeMap<>();
            LocalDate d = start;
            while (!d.isAfter(end)) {
                series.put(d, getPortfolioValue(d, priceProvider));
                d = d.plusDays(1);
            }
            return series;
        }

        /** Calculate daily percentage returns from value time series */
        public static List<BigDecimal> dailyReturns(List<BigDecimal> values) {
            List<BigDecimal> returns = new ArrayList<>();
            for (int i = 1; i < values.size(); i++) {
                BigDecimal prev = values.get(i - 1);
                BigDecimal cur = values.get(i);
                if (prev.compareTo(BigDecimal.ZERO) == 0) {
                    returns.add(BigDecimal.ZERO);
                } else {
                    BigDecimal r = cur.subtract(prev).divide(prev, 10, RoundingMode.HALF_UP);
                    returns.add(r);
                }
            }
            return returns;
        }

        /** Total return: (ending / starting) - 1 */
        public static BigDecimal totalReturn(BigDecimal startValue, BigDecimal endValue) {
            if (startValue.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO;
            return endValue.divide(startValue, 10, RoundingMode.HALF_UP).subtract(BigDecimal.ONE).setScale(6, RoundingMode.HALF_UP);
        }

        /** CAGR = (ending / starting)^(1/years) - 1 */
        public static BigDecimal cagr(BigDecimal start, BigDecimal end, double years) {
            if (start.compareTo(BigDecimal.ZERO) == 0 || years <= 0) return BigDecimal.ZERO;
            double val = Math.pow(end.divide(start, 10, RoundingMode.HALF_UP).doubleValue(), 1.0 / years) - 1.0;
            return BigDecimal.valueOf(val).setScale(6, RoundingMode.HALF_UP);
        }

        /** Annualized volatility from daily returns. Assumes 252 trading days. */
        public static BigDecimal annualizedVolatility(List<BigDecimal> dailyReturns) {
            if (dailyReturns.isEmpty()) return BigDecimal.ZERO;
            double mean = 0.0;
            int n = dailyReturns.size();
            for (BigDecimal r : dailyReturns) mean += r.doubleValue();
            mean /= n;
            double var = 0.0;
            for (BigDecimal r : dailyReturns) {
                double diff = r.doubleValue() - mean;
                var += diff * diff;
            }
            var /= n;
            double std = Math.sqrt(var);
            double ann = std * Math.sqrt(252);
            return BigDecimal.valueOf(ann).setScale(6, RoundingMode.HALF_UP);
        }
    }

    // -- Demo / Usage --

    public static void main(String[] args) {
        // Build a portfolio and price provider
        Portfolio portfolio = new Portfolio();
        MapPriceProvider priceProvider = new MapPriceProvider();

        // Example dates
        LocalDate start = LocalDate.of(2025, 8, 1);
        LocalDate end   = LocalDate.of(2025, 8, 10);

        // Example prices for symbol "AAPL" and "MSFT" across dates
        BigDecimal[] aaplPrices = {
                new BigDecimal("175.00"),
                new BigDecimal("176.50"),
                new BigDecimal("174.30"),
                new BigDecimal("177.00"),
                new BigDecimal("178.20"),
                new BigDecimal("180.00"),
                new BigDecimal("179.50"),
                new BigDecimal("181.00"),
                new BigDecimal("182.40"),
                new BigDecimal("183.00")
        };
        BigDecimal[] msftPrices = {
                new BigDecimal("340.00"),
                new BigDecimal("342.00"),
                new BigDecimal("341.50"),
                new BigDecimal("343.00"),
                new BigDecimal("344.00"),
                new BigDecimal("346.50"),
                new BigDecimal("345.00"),
                new BigDecimal("347.00"),
                new BigDecimal("348.20"),
                new BigDecimal("349.00")
        };

        LocalDate d = start;
        for (int i = 0; i < aaplPrices.length; i++) {
            priceProvider.put(d, "AAPL", aaplPrices[i]);
            priceProvider.put(d, "MSFT", msftPrices[i]);
            d = d.plusDays(1);
        }

        // Transactions:
        // 2025-08-01: Deposit cash 10000
        portfolio.addTransaction(new Transaction(LocalDate.of(2025, 8, 1), TxType.CASH_DEPOSIT, null,
                null, null, new BigDecimal("10000")));

        // 2025-08-02: Buy 20 AAPL @176.50
        portfolio.addTransaction(new Transaction(LocalDate.of(2025, 8, 2), TxType.BUY, "AAPL",
                new BigDecimal("20"), new BigDecimal("176.50"), null));

        // 2025-08-03: Buy 10 MSFT @341.50
        portfolio.addTransaction(new Transaction(LocalDate.of(2025, 8, 3), TxType.BUY, "MSFT",
                new BigDecimal("10"), new BigDecimal("341.50"), null));

        // 2025-08-07: Sell 5 AAPL @179.50
        portfolio.addTransaction(new Transaction(LocalDate.of(2025, 8, 7), TxType.SELL, "AAPL",
                new BigDecimal("5"), new BigDecimal("179.50"), null));

        // Compute value time series
        SortedMap<LocalDate, BigDecimal> series = portfolio.getValueTimeSeries(start, end, priceProvider);

        System.out.println("Date       | Cash    | AAPL qty | MSFT qty | Port.Value");
        System.out.println("-------------------------------------------------------");
        for (LocalDate day : series.keySet()) {
            BigDecimal cash = portfolio.getCashBalance(day);
            Map<String, BigDecimal> holdings = portfolio.getHoldings(day);
            BigDecimal aaplQ = holdings.getOrDefault("AAPL", BigDecimal.ZERO);
            BigDecimal msftQ = holdings.getOrDefault("MSFT", BigDecimal.ZERO);
            System.out.printf("%s | %8s | %8s | %8s | %10s\n",
                    day, cash, aaplQ, msftQ, series.get(day));
        }

        // Compute returns and metrics
        List<BigDecimal> values = new ArrayList<>(series.values());
        BigDecimal startValue = values.get(0);
        BigDecimal endValue = values.get(values.size() - 1);
        List<BigDecimal> dailyRets = Portfolio.dailyReturns(values);
        BigDecimal totalRet = Portfolio.totalReturn(startValue, endValue);
        double daysBetween = ChronoUnit.DAYS.between(start, end);
        double years = Math.max(1.0 / 365.0, daysBetween / 365.0); // avoid zero division
        BigDecimal cagr = Portfolio.cagr(startValue, endValue, years);
        BigDecimal vol = Portfolio.annualizedVolatility(dailyRets);

        System.out.println();
        System.out.println("Portfolio metrics:");
        System.out.println("Start value: " + startValue);
        System.out.println("End value:   " + endValue);
        System.out.println("Total return: " + totalRet.multiply(BigDecimal.valueOf(100)).setScale(4) + "%");
        System.out.println("CAGR:         " + cagr.multiply(BigDecimal.valueOf(100)).setScale(4) + "%");
        System.out.println("Ann. Volatility: " + vol.multiply(BigDecimal.valueOf(100)).setScale(4) + "%");
        System.out.println("Daily returns (as %): ");
        for (BigDecimal r : dailyRets) {
            System.out.print(r.multiply(BigDecimal.valueOf(100)).setScale(4, RoundingMode.HALF_UP) + "%  ");
        }
        System.out.println();
    }
}
