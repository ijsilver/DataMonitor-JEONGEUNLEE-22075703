package org.example.store;

import org.example.model.DataRecord;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class DataStore {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ConcurrentHashMap<String, DataRecord> records = new ConcurrentHashMap<>();
    private final AtomicInteger idCounter = new AtomicInteger(1);
    private final List<String> eventLog = Collections.synchronizedList(new ArrayList<>());
    private ScheduledExecutorService simulator;

    public DataStore() {
        seed();
    }

    private void seed() {
        add("cpu_usage",  "45%",      "OK");
        add("mem_usage",  "62%",      "OK");
        add("disk_io",    "120MB/s",  "OK");
        add("net_in",     "50Mbps",   "OK");
        add("net_out",    "30Mbps",   "OK");
        add("db_conn",    "24",       "OK");
        add("cache_hit",  "94%",      "OK");
        add("error_rate", "0.02%",    "OK");
        add("queue_size", "3",        "OK");
        add("latency_ms", "12ms",     "OK");
    }

    public DataRecord add(String key, String value, String status) {
        String id = String.format("R%04d", idCounter.getAndIncrement());
        DataRecord record = new DataRecord(id, key, value, status);
        records.put(id, record);
        log("ADD " + id + " [" + key + "=" + value + " status=" + status + "]");
        return record;
    }

    public boolean update(String id, String value, String status) {
        DataRecord r = records.get(id.toUpperCase());
        if (r == null) return false;
        r.setValue(value);
        r.setStatus(status);
        log("UPD " + id.toUpperCase() + " [" + value + " status=" + status + "]");
        return true;
    }

    public boolean remove(String id) {
        DataRecord removed = records.remove(id.toUpperCase());
        if (removed == null) return false;
        log("DEL " + id.toUpperCase() + " [" + removed.getKey() + "]");
        return true;
    }

    public DataRecord get(String id) {
        return records.get(id.toUpperCase());
    }

    public List<DataRecord> getAll() {
        List<DataRecord> list = new ArrayList<>(records.values());
        list.sort(Comparator.comparing(DataRecord::getId));
        return list;
    }

    public int count() { return records.size(); }

    public long countByStatus(String status) {
        return records.values().stream()
                .filter(r -> r.getStatus().equalsIgnoreCase(status))
                .count();
    }

    public List<String> getRecentEvents(int limit) {
        synchronized (eventLog) {
            int size = eventLog.size();
            return new ArrayList<>(eventLog.subList(Math.max(0, size - limit), size));
        }
    }

    public void startSimulation() {
        if (simulator != null && !simulator.isShutdown()) return;
        simulator = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "data-sim");
            t.setDaemon(true);
            return t;
        });
        Random rand = new Random();
        simulator.scheduleAtFixedRate(() -> {
            List<DataRecord> all = getAll();
            if (all.isEmpty()) return;
            DataRecord rec = all.get(rand.nextInt(all.size()));
            String newVal = simulateValue(rec.getKey(), rand);
            String newStatus = rand.nextInt(10) < 8 ? "OK" : (rand.nextInt(2) == 0 ? "WARN" : "ERR");
            update(rec.getId(), newVal, newStatus);
        }, 1, 2, TimeUnit.SECONDS);
        log("--- simulation started ---");
    }

    public void stopSimulation() {
        if (simulator != null) {
            simulator.shutdownNow();
            simulator = null;
            log("--- simulation stopped ---");
        }
    }

    public boolean isSimulating() {
        return simulator != null && !simulator.isShutdown();
    }

    private void log(String msg) {
        String entry = "[" + LocalDateTime.now().format(TS_FMT) + "] " + msg;
        synchronized (eventLog) {
            eventLog.add(entry);
            while (eventLog.size() > 200) eventLog.remove(0);
        }
    }

    private String simulateValue(String key, Random rand) {
        return switch (key) {
            case "cpu_usage"  -> (15 + rand.nextInt(75)) + "%";
            case "mem_usage"  -> (35 + rand.nextInt(55)) + "%";
            case "disk_io"    -> (5  + rand.nextInt(250)) + "MB/s";
            case "net_in"     -> (1  + rand.nextInt(120)) + "Mbps";
            case "net_out"    -> (1  + rand.nextInt(80))  + "Mbps";
            case "db_conn"    -> String.valueOf(1 + rand.nextInt(120));
            case "cache_hit"  -> (65 + rand.nextInt(34)) + "%";
            case "error_rate" -> String.format("%.3f%%", rand.nextDouble() * 3);
            case "queue_size" -> String.valueOf(rand.nextInt(500));
            case "latency_ms" -> (1  + rand.nextInt(200)) + "ms";
            default           -> "val-" + rand.nextInt(9999);
        };
    }
}
