package com.irctc.divi;

import com.irctc.aditya.InMemoryDataStore;
import com.irctc.aditya.InputValidator;

public class AuthService {
    private final InMemoryDataStore dataStore;
    public AuthService(InMemoryDataStore dataStore) {
        this.dataStore = dataStore;
        if (com.irctc.aditya.DatabaseConnection.enabled()) {
            try {
                loadAccounts();
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("Cannot load accounts: " + e.getMessage(), e);
            }
        }
    }

    public User login(String username, String password) throws InputValidator.ValidationException {
        if (username == null || username.trim().isEmpty()) {
            throw new InputValidator.ValidationException("Username cannot be empty.");
        }
        if (password == null || password.trim().isEmpty()) {
            throw new InputValidator.ValidationException("Password cannot be empty.");
        }
        User user = dataStore.getUser(username.trim());
        if (user == null) {
            throw new InputValidator.ValidationException("User '" + username + "' not found. Please register first.");
        }
        if (!passwordMatches(password, user.getPassword())) {
            throw new InputValidator.ValidationException("Invalid password. Please try again.");
        }
        return user;
    }

    public Passenger registerPassenger(String username, String password, String fullName,
    String email, String phone, int age, String gender)
    throws InputValidator.ValidationException {
        InputValidator.validateUsername(username);
        InputValidator.validatePassword(password);
        InputValidator.validateFullName(fullName);
        InputValidator.validateEmail(email);
        InputValidator.validatePhone(phone);
        InputValidator.validateAge(age);
        if (dataStore.isUsernameTaken(username)) {
            throw new InputValidator.ValidationException("Username '" + username + "' is already registered. Please choose another.");
        }
        String userId = "USR-" + java.util.UUID.randomUUID().toString();
        Passenger newPassenger = new Passenger(userId, username.trim().toLowerCase(java.util.Locale.ROOT), hashPassword(password), fullName.trim(),
        email.trim(), phone.trim(), age, gender);
        if (com.irctc.aditya.DatabaseConnection.enabled()) {
            try {
                saveAccount(newPassenger, false);
            } catch (java.sql.SQLException e) {
                throw new InputValidator.ValidationException("Cannot save account: " + e.getMessage());
            }
        }
        dataStore.addUser(newPassenger);
        return newPassenger;
    }
    // Java's built-in password hashing; SQL never stores the raw password.
    private static String hashPassword(String password) {
        byte[] salt = new byte[16];
        new java.security.SecureRandom().nextBytes(salt);
        return "pbkdf2$" + java.util.Base64.getEncoder().encodeToString(salt)
                + "$" + derive(password, salt);
    }

    private static String derive(String password, byte[] salt) {
        javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                password.toCharArray(), salt, 600000, 256);
        try {
            javax.crypto.SecretKeyFactory factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = factory.generateSecret(spec).getEncoded();
            return java.util.Base64.getEncoder().encodeToString(hash);
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing unavailable", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static boolean passwordMatches(String password, String stored) {
        if (!stored.startsWith("pbkdf2$")) {
            return stored.equals(password); // Existing demo-only accounts.
        }
        String[] parts = stored.split("\\$");
        String actual = derive(password, java.util.Base64.getDecoder().decode(parts[1]));
        return java.security.MessageDigest.isEqual(actual.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                parts[2].getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void saveAccount(User user, boolean seed) throws java.sql.SQLException {
        String sql = "INSERT INTO user_account VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        if (seed) {
            sql += " ON DUPLICATE KEY UPDATE username = username";
        }
        try (java.sql.Connection c = com.irctc.aditya.DatabaseConnection.connect();
             java.sql.PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, user.getUsername().toLowerCase(java.util.Locale.ROOT));
            st.setString(2, user.getUserId());
            String stored = user.getPassword();
            st.setString(3, stored.startsWith("pbkdf2$") ? stored : hashPassword(stored));
            st.setString(4, user.getFullName());
            st.setString(5, user.getEmail());
            st.setString(6, user.getPhone());
            st.setString(7, user.getRole());
            st.setNull(8, java.sql.Types.INTEGER);
            st.setNull(9, java.sql.Types.VARCHAR);
            st.setNull(10, java.sql.Types.VARCHAR);
            st.setNull(11, java.sql.Types.VARCHAR);
            if (user instanceof Passenger) {
                Passenger passenger = (Passenger) user;
                st.setInt(8, passenger.getAge());
                st.setString(9, passenger.getGender());
            } else if (user instanceof Admin) {
                Admin admin = (Admin) user;
                st.setString(10, admin.getEmployeeId());
                st.setString(11, admin.getDepartment());
            }
            st.executeUpdate();
        }
    }

    private void loadAccounts() throws java.sql.SQLException {
        for (User user : dataStore.getAllUsers()) {
            saveAccount(user, true);
        }
        try (java.sql.Connection c = com.irctc.aditya.DatabaseConnection.connect();
             java.sql.Statement st = c.createStatement();
             java.sql.ResultSet r = st.executeQuery("SELECT * FROM user_account")) {
            while (r.next()) {
                String id = r.getString("user_id");
                String username = r.getString("username");
                String hash = r.getString("password_hash");
                String name = r.getString("full_name");
                String email = r.getString("email");
                String phone = r.getString("phone");
                User user;
                if ("ADMIN".equals(r.getString("role"))) {
                    user = new Admin(id, username, hash, name, email, phone,
                            r.getString("employee_id"), r.getString("department"));
                } else {
                    user = new Passenger(id, username, hash, name, email, phone,
                            r.getInt("age"), r.getString("gender"));
                }
                dataStore.addUser(user);
            }
        }
    }
}
