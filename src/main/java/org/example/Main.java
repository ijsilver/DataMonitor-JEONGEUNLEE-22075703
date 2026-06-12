package org.example;

import org.example.console.AdminConsole;
import org.example.store.DataStore;

public class Main {
    public static void main(String[] args) {
        DataStore store = new DataStore();
        AdminConsole console = new AdminConsole(store);
        console.run();
    }
}
