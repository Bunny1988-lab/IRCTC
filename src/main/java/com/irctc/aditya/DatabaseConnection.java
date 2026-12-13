package com.irctc.aditya;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseConnection {
    public static boolean enabled() {
        String username = System.getenv("IRCTC_DB_USER");
        return username != null && !username.trim().isEmpty();
    }

    public static Connection connect() throws SQLException {
        String username = System.getenv("IRCTC_DB_USER");
        String password = System.getenv("IRCTC_DB_PASSWORD");
        if (username == null || username.trim().isEmpty()) {
            throw new SQLException("IRCTC_DB_USER environment variable is not set.");
        }
        if (password == null) {
            password = "";
        }
        String dbName = System.getenv("IRCTC_DB_NAME");
        if (dbName == null || dbName.trim().isEmpty()) {
            dbName = "irctc_project";
        }
        String url = "jdbc:mysql://localhost:3306/" + dbName.trim();
        return DriverManager.getConnection(url, username.trim(), password);
    }

    public static void printConfigInstructions() {
        System.out.println("\nTo configure MySQL in PowerShell (current terminal):");
        System.out.println("  $env:IRCTC_DB_USER = \"root\"");
        System.out.println("  $env:IRCTC_DB_PASSWORD = \"your_mysql_password\"");
        System.out.println("\nTo save permanently across terminal restarts:");
        System.out.println("  [Environment]::SetEnvironmentVariable(\"IRCTC_DB_USER\", \"root\", \"User\")");
        System.out.println("  [Environment]::SetEnvironmentVariable(\"IRCTC_DB_PASSWORD\", \"your_mysql_password\", \"User\")");
        System.out.println("  (Then open a new PowerShell window and run: java -cp \"bin;lib/*\" com.irctc.divi.Main)");
        System.out.println("\nFor temporary in-memory testing only (no persistence):");
        System.out.println("  java -cp \"bin;lib/*\" com.irctc.divi.Main --demo");
    }

    public static void checkConnection() throws SQLException {
        try (Connection connection = connect();
             java.sql.Statement statement = connection.createStatement();
             java.sql.ResultSet result = statement.executeQuery("SELECT 1")) {
            if (result.next()) {
                System.out.println("MySQL JDBC connection successful.");
            }
        }
    }
}
