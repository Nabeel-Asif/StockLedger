import java.nio.file.*;
import java.math.BigDecimal;
import java.util.Comparator;

public class StockLedgerTest {
    static int passed;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        passed++;
    }
    static void rejects(Runnable r, String name) {
        try { r.run(); } catch (IllegalArgumentException | ArithmeticException e) { passed++; return; }
        throw new AssertionError(name);
    }
    public static void main(String[] args) throws Exception {
        var l = new StockLedger.Ledger();
        l.add("A1", "Phone, \"Blue\"", StockLedger.money("157000"));
        l.add("B2", "Cable", StockLedger.money("1000"));
        check(l.inventoryValue().equals(new BigDecimal("158000.00")), "inventory");
        rejects(() -> l.add("A1", "duplicate", StockLedger.money("1")), "duplicate ID");
        rejects(() -> l.add("", "blank", StockLedger.money("1")), "blank ID");
        rejects(() -> StockLedger.money("-1"), "negative amount");
        rejects(() -> StockLedger.money("1.001"), "excess precision");
        rejects(() -> l.sell("missing", StockLedger.money("1")), "unknown ID");
        l.sell("A1", StockLedger.money("180000"));
        check(l.profit().equals(new BigDecimal("23000.00")), "profit");
        check(l.revenue().equals(new BigDecimal("180000.00")), "revenue");
        check(l.inventoryValue().equals(new BigDecimal("1000.00")), "remaining inventory");
        rejects(() -> l.sell("A1", StockLedger.money("1")), "duplicate sale");
        check(l.search("PHONE").size() == 1, "case insensitive search");
        l.sell("B2", StockLedger.money("800"));
        check(l.profit().equals(new BigDecimal("22800.00")), "loss included");
        Path dir = Files.createTempDirectory("stockledger-test");
        try {
            Path data = dir.resolve("data.properties");
            StockLedger.save(data, l);
            var restored = StockLedger.load(data);
            check(restored.items.equals(l.items), "persistence round trip");
            StockLedger.save(data, restored);
            check(StockLedger.load(data).items.equals(l.items), "atomic replacement");
            Path csv = dir.resolve("report.csv");
            StockLedger.export(csv, restored);
            check(Files.readString(csv).contains("\"Phone, \"\"Blue\"\"\""), "CSV escaping");
            check(StockLedger.csv("=1+1").equals("\"'=1+1\""), "CSV formula guard");
            try { StockLedger.export(csv, restored); throw new AssertionError("overwrite protection"); }
            catch (FileAlreadyExistsException e) { passed++; }
        } finally {
            try (var paths = Files.walk(dir)) { for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p); }
        }
        System.out.println("Passed " + passed + " checks.");
    }
}
