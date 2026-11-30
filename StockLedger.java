import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Offline inventory and realized-profit tracker for small resellers. */
public final class StockLedger {
    record Item(String id, String name, BigDecimal cost, BigDecimal sale) {
        boolean sold() { return sale != null; }
    }

    static BigDecimal money(String value) {
        BigDecimal n = new BigDecimal(value).setScale(2, java.math.RoundingMode.UNNECESSARY);
        if (n.signum() < 0) throw new IllegalArgumentException("Amount cannot be negative");
        return n;
    }

    static final class Ledger {
        final Map<String, Item> items = new LinkedHashMap<>();
        void add(String id, String name, BigDecimal cost) {
            if (id.isBlank() || name.isBlank()) throw new IllegalArgumentException("ID and name are required");
            if (items.containsKey(id)) throw new IllegalArgumentException("ID already exists: " + id);
            items.put(id, new Item(id, name, money(cost.toPlainString()), null));
        }
        void sell(String id, BigDecimal price) {
            Item item = items.get(id);
            if (item == null) throw new IllegalArgumentException("Unknown ID: " + id);
            if (item.sold()) throw new IllegalArgumentException("Item already sold: " + id);
            items.put(id, new Item(id, item.name(), item.cost(), money(price.toPlainString())));
        }
        BigDecimal inventoryValue() {
            return items.values().stream().filter(i -> !i.sold()).map(Item::cost)
                    .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        }
        BigDecimal revenue() {
            return items.values().stream().filter(Item::sold).map(Item::sale)
                    .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        }
        BigDecimal profit() {
            return items.values().stream().filter(Item::sold).map(i -> i.sale().subtract(i.cost()))
                    .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        }
        List<Item> search(String query) {
            String q = query.toLowerCase(Locale.ROOT);
            return items.values().stream().filter(i -> i.id().toLowerCase(Locale.ROOT).contains(q)
                    || i.name().toLowerCase(Locale.ROOT).contains(q)).toList();
        }
    }

    // Properties escape arbitrary names and IDs; Base64 is used only for key encoding.
    // It is not encryption. Keep the ledger private if it contains business data.
    static String key(String id) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(id.getBytes(StandardCharsets.UTF_8));
    }
    static Ledger load(Path path) throws IOException {
        Ledger ledger = new Ledger();
        if (!Files.exists(path)) return ledger;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(path)) { p.load(r); }
        for (String k : new TreeSet<>(p.stringPropertyNames())) {
            if (!k.endsWith(".name")) continue;
            String prefix = k.substring(0, k.length() - 5);
            String id = new String(Base64.getUrlDecoder().decode(prefix), StandardCharsets.UTF_8);
            String cost = p.getProperty(prefix + ".cost");
            if (cost == null) throw new IOException("Missing cost for " + id);
            ledger.add(id, p.getProperty(k), money(cost));
            String sale = p.getProperty(prefix + ".sale");
            if (sale != null) ledger.sell(id, money(sale));
        }
        return ledger;
    }
    static void save(Path path, Ledger ledger) throws IOException {
        Path target = path.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Properties p = new Properties();
        for (Item i : ledger.items.values()) {
            String prefix = key(i.id());
            p.setProperty(prefix + ".name", i.name());
            p.setProperty(prefix + ".cost", i.cost().toPlainString());
            if (i.sold()) p.setProperty(prefix + ".sale", i.sale().toPlainString());
        }
        Path tmp = Files.createTempFile(target.getParent(), "stockledger-", ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp)) { p.store(w, "StockLedger v1"); }
            try { Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
    static String csv(String value) {
        // Prevent spreadsheet formula execution from user-supplied text fields.
        if (!value.isEmpty() && "=+-@\t\r\n".indexOf(value.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
    static void export(Path path, Ledger ledger) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            w.write("id,name,cost,sale,profit,status\n");
            for (Item i : ledger.items.values()) {
                w.write(csv(i.id()) + "," + csv(i.name()) + "," + i.cost() + ","
                        + (i.sold() ? i.sale() + "," + i.sale().subtract(i.cost()) + ",SOLD" : ",,IN_STOCK") + "\n");
            }
        }
    }
    static void printItems(Collection<Item> items) {
        if (items.isEmpty()) { System.out.println("No matching items."); return; }
        for (Item i : items) System.out.printf("%s | %s | cost %s | %s%n", i.id(), i.name(), i.cost(),
                i.sold() ? "sold " + i.sale() + " | profit " + i.sale().subtract(i.cost()) : "IN STOCK");
    }
    static void require(String[] args, int n) {
        if (args.length != n) throw new IllegalArgumentException("Wrong number of arguments. See help.");
    }
    static void help() {
        System.out.println("""
                StockLedger — offline resale inventory
                Commands:
                  add ID "ITEM NAME" COST
                  sell ID SALE_PRICE
                  list
                  search "QUERY"
                  summary
                  export FILE.csv
                  help
                Set STOCKLEDGER_FILE to choose a data file (default: ledger.properties).
                Use a single currency throughout. Amounts allow up to two decimal places.
                """);
    }
    public static void main(String[] args) {
        if (args.length == 0 || args[0].equals("help")) { help(); return; }
        Path path = Path.of(System.getenv().getOrDefault("STOCKLEDGER_FILE", "ledger.properties"));
        try {
            Ledger l = load(path);
            switch (args[0]) {
                case "add" -> { require(args, 4); l.add(args[1], args[2], money(args[3])); save(path, l); System.out.println("Added " + args[1]); }
                case "sell" -> { require(args, 3); l.sell(args[1], money(args[2])); save(path, l); System.out.println("Recorded sale for " + args[1]); }
                case "list" -> { require(args, 1); printItems(l.items.values()); }
                case "search" -> { require(args, 2); printItems(l.search(args[1])); }
                case "summary" -> { require(args, 1); long sold = l.items.values().stream().filter(Item::sold).count();
                    System.out.printf("In stock: %d%nSold: %d%nInventory at cost: %s%nRevenue: %s%nRealized gross profit: %s%n",
                            l.items.size()-sold, sold, l.inventoryValue(), l.revenue(), l.profit()); }
                case "export" -> { require(args, 2); export(Path.of(args[1]), l); System.out.println("Exported " + args[1]); }
                default -> throw new IllegalArgumentException("Unknown command. See help.");
            }
        } catch (IOException | IllegalArgumentException | ArithmeticException e) {
            System.err.println("Error: " + e.getMessage()); System.exit(1);
        }
    }
}
