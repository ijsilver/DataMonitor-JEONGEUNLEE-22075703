package org.example.console;

import org.example.model.DataRecord;
import org.example.store.DataStore;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;

public class AdminConsole {

    private static final String ESC    = "";
    private static final String RESET  = ESC + "[0m";
    private static final String BOLD   = ESC + "[1m";
    private static final String DIM    = ESC + "[2m";
    private static final String RED    = ESC + "[31m";
    private static final String GREEN  = ESC + "[32m";
    private static final String YELLOW = ESC + "[33m";
    private static final String CYAN   = ESC + "[36m";
    private static final String WHITE  = ESC + "[37m";
    private static final String CLEAR  = ESC + "[2J" + ESC + "[H";
    private static final String BORDER = ESC + "[37m";

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATETIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DataStore store;
    private final Scanner scanner;
    private boolean running = true;
    private volatile boolean watchActive = false;

    public AdminConsole(DataStore store) {
        this.store = store;
        this.scanner = new Scanner(System.in);
    }

    public void run() {
        printBanner();
        store.startSimulation();

        while (running) {
            prompt();
            if (!scanner.hasNextLine()) break;
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;

            String[] parts = line.split("\\s+", 4);
            dispatch(parts[0].toLowerCase(), parts);
        }
    }

    private void dispatch(String cmd, String[] parts) {
        switch (cmd) {
            case "list", "ls"          -> cmdList(parts);
            case "get"                 -> cmdGet(parts);
            case "add"                 -> cmdAdd(parts);
            case "update", "upd", "u"  -> cmdUpdate(parts);
            case "delete", "del", "rm" -> cmdDelete(parts);
            case "watch", "w"          -> cmdWatch(parts);
            case "stats", "st"         -> cmdStats();
            case "log", "events"       -> cmdLog(parts);
            case "sim"                 -> cmdSim(parts);
            case "help", "?"           -> printHelp();
            case "clear", "cls"        -> System.out.print(CLEAR);
            case "exit", "quit", "q"   -> cmdExit();
            default -> println(RED + "Unknown command: " + cmd + RESET
                    + DIM + "  (type 'help')" + RESET);
        }
    }

    // --- list ---

    private void cmdList(String[] parts) {
        String filter = parts.length > 1 ? parts[1].toUpperCase() : null;
        List<DataRecord> rows = store.getAll().stream()
                .filter(r -> filter == null || r.getStatus().equalsIgnoreCase(filter))
                .toList();
        printTable(rows, filter);
    }

    // --- get ---

    private void cmdGet(String[] parts) {
        if (parts.length < 2) { usage("get <id>"); return; }
        DataRecord r = store.get(parts[1]);
        if (r == null) { notFound(parts[1]); return; }

        System.out.println();
        boxTitle("Record Detail");
        field("ID",      BOLD + r.getId() + RESET);
        field("Key",     r.getKey());
        field("Value",   BOLD + r.getValue() + RESET);
        field("Status",  colorStatus(r.getStatus()));
        field("Created", r.getCreatedAtFormatted());
        field("Updated", r.getUpdatedAtFormatted());
        System.out.println();
    }

    // --- add ---

    private void cmdAdd(String[] parts) {
        if (parts.length < 3) { usage("add <key> <value> [status]"); return; }
        String key    = parts[1];
        String value  = parts[2];
        String status = parts.length > 3 ? parts[3].toUpperCase() : "OK";
        DataRecord r  = store.add(key, value, status);
        println(GREEN + "  + Added " + BOLD + r.getId() + RESET + GREEN
                + "  [" + key + " = " + value + "  status=" + status + "]" + RESET);
    }

    // --- update ---

    private void cmdUpdate(String[] parts) {
        if (parts.length < 3) { usage("update <id> <value> [status]"); return; }
        String id     = parts[1];
        String value  = parts[2];
        String status = parts.length > 3 ? parts[3].toUpperCase() : "OK";
        if (store.update(id, value, status)) {
            println(GREEN + "  ~ Updated " + BOLD + id.toUpperCase() + RESET
                    + GREEN + "  -> " + value + "  status=" + status + RESET);
        } else {
            notFound(id);
        }
    }

    // --- delete ---

    private void cmdDelete(String[] parts) {
        if (parts.length < 2) { usage("delete <id>"); return; }
        if (store.remove(parts[1])) {
            println(YELLOW + "  - Deleted " + BOLD + parts[1].toUpperCase() + RESET);
        } else {
            notFound(parts[1]);
        }
    }

    // --- watch ---

    private void cmdWatch(String[] parts) {
        int intervalSec = 2;
        if (parts.length > 1) {
            try { intervalSec = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) {}
        }
        final int interval = intervalSec;

        println(YELLOW + "  Watch mode (refresh every " + interval
                + "s) -- press Enter to stop" + RESET);
        watchActive = true;

        Thread stopper = new Thread(() -> {
            try { scanner.nextLine(); } catch (Exception ignored) {}
            watchActive = false;
        }, "watch-stopper");
        stopper.setDaemon(true);
        stopper.start();

        try {
            while (watchActive) {
                System.out.print(CLEAR);
                renderWatchFrame(interval);
                Thread.sleep(interval * 1000L);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            watchActive = false;
        }
        System.out.print(CLEAR);
        println(GREEN + "  Watch mode stopped." + RESET);
    }

    // --- stats ---

    private void cmdStats() {
        long ok   = store.countByStatus("OK");
        long warn = store.countByStatus("WARN");
        long err  = store.countByStatus("ERR");
        int total = store.count();

        System.out.println();
        println(CYAN + BOLD + "  Statistics" + RESET);
        println(CYAN + "  ----------------------------" + RESET);
        System.out.printf("  Total  : " + BOLD + "%d" + RESET + "%n", total);
        System.out.printf("  " + GREEN + "OK   : " + BOLD + "%d" + RESET + "%n", ok);
        System.out.printf("  " + YELLOW + "WARN : " + BOLD + "%d" + RESET + "%n", warn);
        System.out.printf("  " + RED + "ERR  : " + BOLD + "%d" + RESET + "%n", err);
        System.out.println();
    }

    // --- log ---

    private void cmdLog(String[] parts) {
        int limit = 15;
        if (parts.length > 1) {
            try { limit = Integer.parseInt(parts[1]); } catch (NumberFormatException ignored) {}
        }
        List<String> events = store.getRecentEvents(limit);
        System.out.println();
        println(CYAN + BOLD + "  Event Log  (last " + events.size() + ")" + RESET);
        println(CYAN + "  ----------------------------------------" + RESET);
        for (String e : events) println("  " + DIM + e + RESET);
        System.out.println();
    }

    // --- sim ---

    private void cmdSim(String[] parts) {
        if (parts.length < 2) { usage("sim <on|off>"); return; }
        switch (parts[1].toLowerCase()) {
            case "off" -> { store.stopSimulation(); println(YELLOW + "  Simulation stopped." + RESET); }
            case "on"  -> { store.startSimulation(); println(GREEN  + "  Simulation started." + RESET); }
            default    -> usage("sim <on|off>");
        }
    }

    // --- exit ---

    private void cmdExit() {
        store.stopSimulation();
        System.out.println();
        println(CYAN + "  Goodbye!" + RESET);
        System.out.println();
        running = false;
    }

    // --- Watch frame ---

    private void renderWatchFrame(int interval) {
        String now = LocalDateTime.now().format(DATETIME_FMT);
        String simBadge = store.isSimulating()
                ? GREEN + "SIM:ON" + RESET
                : YELLOW + "SIM:OFF" + RESET;

        System.out.printf("%s%s[WATCH] Data Monitor%s  %s%s  refresh:%ds  %s%n%n",
                BOLD, CYAN, RESET, DIM, now, interval, simBadge);

        printTable(store.getAll(), null);
        printInlineStats();
        printInlineLog(6);
        System.out.println();
        println(DIM + "  Press Enter to exit watch mode..." + RESET);
    }

    // --- Table rendering ---

    private static final String HDR =
            "  +--------+-----------------+----------------------+----------+------------+";
    private static final String ROW_FMT =
            BORDER + "  |" + RESET
            + " %-6s " + BORDER + "|" + RESET
            + " %-15s " + BORDER + "|" + RESET
            + " %-20s " + BORDER + "|" + RESET
            + " %s " + BORDER + "|" + RESET
            + " %-10s " + BORDER + "|" + RESET + "%n";

    private void printTable(List<DataRecord> rows, String filter) {
        System.out.println();
        System.out.println(BORDER + HDR + RESET);
        System.out.printf(BORDER + "  |" + RESET + BOLD
                + " %-6s " + RESET + BORDER + "|" + RESET + BOLD
                + " %-15s " + RESET + BORDER + "|" + RESET + BOLD
                + " %-20s " + RESET + BORDER + "|" + RESET + BOLD
                + " %-8s " + RESET + BORDER + "|" + RESET + BOLD
                + " %-10s " + RESET + BORDER + "|" + RESET + "%n",
                "ID", "KEY", "VALUE", "STATUS", "UPDATED");
        System.out.println(BORDER + HDR + RESET);

        if (rows.isEmpty()) {
            println(BORDER + "  |" + RESET + DIM + "  (no records)" + RESET);
        } else {
            for (DataRecord r : rows) printRow(r);
        }

        System.out.println(BORDER + HDR + RESET);
        String note = rows.size() + " record(s)"
                + (filter != null ? " [filter: " + filter + "]" : "");
        System.out.println(DIM + "  " + note + RESET);
        System.out.println();
    }

    private void printRow(DataRecord r) {
        String statusPad     = String.format("%-8s", r.getStatus());
        String statusColored = colorStatus(statusPad);
        String updated       = r.getUpdatedAt().format(TIME_FMT);

        System.out.printf(BORDER + "  |" + RESET
                + " %-6s " + BORDER + "|" + RESET
                + " %-15s " + BORDER + "|" + RESET
                + " %-20s " + BORDER + "|" + RESET
                + " %s " + BORDER + "|" + RESET
                + " %-10s " + BORDER + "|" + RESET + "%n",
                r.getId(),
                trunc(r.getKey(), 15),
                trunc(r.getValue(), 20),
                statusColored,
                updated);
    }

    private void printInlineStats() {
        long ok   = store.countByStatus("OK");
        long warn = store.countByStatus("WARN");
        long err  = store.countByStatus("ERR");
        System.out.printf("  Status:  "
                + GREEN  + "OK %d  " + RESET
                + YELLOW + "WARN %d  " + RESET
                + RED    + "ERR %d" + RESET + "%n%n", ok, warn, err);
    }

    private void printInlineLog(int limit) {
        List<String> events = store.getRecentEvents(limit);
        if (events.isEmpty()) return;
        println(CYAN + "  Recent Events:" + RESET);
        for (String e : events) println("    " + DIM + e + RESET);
        System.out.println();
    }

    // --- Banner & help ---

    private void printBanner() {
        System.out.print(CLEAR);
        System.out.println(CYAN + BOLD);
        System.out.println("  +----------------------------------------------+");
        System.out.println("  |   DATA MONITOR -- Admin Console  v0.1-PoC   |");
        System.out.println("  +----------------------------------------------+");
        System.out.println(RESET);
        System.out.println(WHITE + "  Simulation: " + GREEN + "STARTING" + RESET);
        System.out.println(DIM + "  Type 'help' for available commands." + RESET);
        System.out.println();
    }

    private void printHelp() {
        System.out.println();
        println(CYAN + BOLD + "  Commands" + RESET);
        println(CYAN + "  --------------------------------------------------------" + RESET);
        helpLine("list [STATUS]",                "List records (filter: OK / WARN / ERR)");
        helpLine("get <id>",                     "Show detail of a record");
        helpLine("add <key> <value> [status]",   "Add a new record");
        helpLine("update <id> <value> [status]", "Update a record");
        helpLine("delete <id>",                  "Delete a record");
        helpLine("watch [sec]",                  "Real-time auto-refresh view (default 2s)");
        helpLine("stats",                        "Summary statistics");
        helpLine("log [n]",                      "Recent event log (default 15)");
        helpLine("sim <on|off>",                 "Start / stop background simulation");
        helpLine("clear",                        "Clear screen");
        helpLine("exit",                         "Quit");
        System.out.println();
    }

    private void helpLine(String cmd, String desc) {
        System.out.printf("  " + BOLD + "%-32s" + RESET + " %s%n", cmd, desc);
    }

    // --- Helpers ---

    private void prompt() {
        String simBadge = store.isSimulating()
                ? GREEN + "*" + RESET
                : YELLOW + "-" + RESET;
        System.out.printf("%s  admin%s[%s]%s > ",
                CYAN + BOLD, RESET, simBadge, RESET);
    }

    private String colorStatus(String status) {
        String s = status.trim().toUpperCase();
        return switch (s) {
            case "OK"   -> GREEN  + status + RESET;
            case "WARN" -> YELLOW + status + RESET;
            case "ERR"  -> RED    + status + RESET;
            default     -> WHITE  + status + RESET;
        };
    }

    private String trunc(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "~";
    }

    private void println(String s) { System.out.println(s); }

    private void usage(String u) {
        println(YELLOW + "  Usage: " + u + RESET);
    }

    private void notFound(String id) {
        println(RED + "  Not found: " + id.toUpperCase() + RESET);
    }

    private void boxTitle(String title) {
        println(CYAN + "  --- " + BOLD + title + RESET + CYAN + " ---" + RESET);
    }

    private void field(String label, String value) {
        System.out.printf("  %-8s : %s%n", label, value);
    }
}
