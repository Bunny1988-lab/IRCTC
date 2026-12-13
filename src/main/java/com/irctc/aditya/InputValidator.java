package com.irctc.aditya;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public class InputValidator {
    public static class ValidationException extends Exception {
        public ValidationException(String message) {
            super(message);
        }
    }

    public static void validateUsername(String username) throws ValidationException {
        if (username == null || username.trim().length() < 3) {
            throw new ValidationException("Username must be at least 3 characters long.");
        }
        String clean = username.trim();
        for (int i = 0; i < clean.length(); i++) {
            char ch = clean.charAt(i);
            boolean isLetter = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
            boolean isDigit = (ch >= '0' && ch <= '9');
            if (!isLetter && !isDigit && ch != '_') {
                throw new ValidationException("Username can only contain alphanumeric characters and underscores.");
            }
        }
    }

    public static void validatePassword(String password) throws ValidationException {
        if (password == null || password.length() < 4) {
            throw new ValidationException("Password must be at least 4 characters long.");
        }
    }

    public static void validateFullName(String fullName) throws ValidationException {
        if (fullName == null || fullName.trim().length() < 2) {
            throw new ValidationException("Full name must be at least 2 characters.");
        }
    }

    public static void validateEmail(String email) throws ValidationException {
        if (email == null) {
            throw new ValidationException("Invalid email format. Example: user@example.com");
        }
        String clean = email.trim();
        int atIndex = clean.indexOf('@');
        int lastAtIndex = clean.lastIndexOf('@');
        int dotIndex = clean.lastIndexOf('.');
        if (clean.contains(" ") || atIndex < 1 || atIndex != lastAtIndex
                || dotIndex <= atIndex + 1 || dotIndex >= clean.length() - 2) {
            throw new ValidationException("Invalid email format. Example: user@example.com");
        }
    }

    public static void validatePhone(String phone) throws ValidationException {
        if (phone == null) {
            throw new ValidationException("Invalid phone number. Must be a 10-digit Indian mobile number starting with 6-9.");
        }
        String clean = phone.trim();
        if (clean.length() != 10 || clean.charAt(0) < '6' || clean.charAt(0) > '9') {
            throw new ValidationException("Invalid phone number. Must be a 10-digit Indian mobile number starting with 6-9.");
        }
        for (int i = 0; i < clean.length(); i++) {
            char ch = clean.charAt(i);
            if (ch < '0' || ch > '9') {
                throw new ValidationException("Invalid phone number. Must be a 10-digit Indian mobile number starting with 6-9.");
            }
        }
    }

    public static void validateAge(int age) throws ValidationException {
        if (age < 1 || age > 120) {
            throw new ValidationException("Age must be between 1 and 120.");
        }
    }

    public static String validatePassengerName(String name) throws ValidationException {
        if (name == null || name.trim().length() < 2) {
            throw new ValidationException("Passenger name must be at least 2 characters.");
        }
        String trimmed = name.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (!Character.isLetter(ch) && ch != ' ') {
                throw new ValidationException("Passenger name must contain only letters and spaces (no numbers).");
            }
        }
        return trimmed;
    }

    public static String validateGender(String gender) throws ValidationException {
        if (gender == null) {
            throw new ValidationException("Gender cannot be empty. Enter Male, Female, or Other.");
        }
        String clean = gender.trim();
        if (clean.equalsIgnoreCase("Male")) {
            return "Male";
        } else if (clean.equalsIgnoreCase("Female")) {
            return "Female";
        } else if (clean.equalsIgnoreCase("Other")) {
            return "Other";
        }
        throw new ValidationException("Invalid gender. Please enter Male, Female, or Other.");
    }

    public static String validateBerthPreference(String preference) throws ValidationException {
        if (preference == null || preference.trim().isEmpty()) {
            throw new ValidationException("Berth preference cannot be empty. Enter Lower, Middle, Upper, Side Lower, Side Upper, or No Preference.");
        }
        String clean = preference.trim().toUpperCase().replace('_', ' ');
        if (clean.equals("LOWER")) {
            return "LOWER";
        } else if (clean.equals("MIDDLE")) {
            return "MIDDLE";
        } else if (clean.equals("UPPER")) {
            return "UPPER";
        } else if (clean.equals("SIDE LOWER")) {
            return "SIDE_LOWER";
        } else if (clean.equals("SIDE UPPER")) {
            return "SIDE_UPPER";
        } else if (clean.equals("NO PREFERENCE") || clean.equals("ANY")) {
            return "NO PREFERENCE";
        }
        throw new ValidationException("Invalid berth preference. Enter Lower, Middle, Upper, Side Lower, Side Upper, or No Preference.");
    }

    public static void validateTrainNumber(String trainNumber) throws ValidationException {
        if (trainNumber == null) {
            throw new ValidationException("Train number must be a 5-digit numeric string (e.g., 12301, 22436).");
        }
        String clean = trainNumber.trim();
        if (clean.length() != 5) {
            throw new ValidationException("Train number must be a 5-digit numeric string (e.g., 12301, 22436).");
        }
        for (int i = 0; i < clean.length(); i++) {
            char ch = clean.charAt(i);
            if (ch < '0' || ch > '9') {
                throw new ValidationException("Train number must be a 5-digit numeric string (e.g., 12301, 22436).");
            }
        }
    }

    public static void validateTravelDate(String travelDate) throws ValidationException {
        if (travelDate == null) {
            throw new ValidationException("Invalid date format. Please enter the date as YYYY-MM-DD.");
        }
        String clean = travelDate.trim();
        if (clean.length() != 10 || clean.charAt(4) != '-' || clean.charAt(7) != '-') {
            throw new ValidationException("Invalid date format. Please enter the date as YYYY-MM-DD.");
        }
        for (int i = 0; i < clean.length(); i++) {
            if (i == 4 || i == 7) {
                continue;
            }
            char ch = clean.charAt(i);
            if (ch < '0' || ch > '9') {
                throw new ValidationException("Invalid date format. Please enter the date as YYYY-MM-DD.");
            }
        }
        try {
            LocalDate date = LocalDate.parse(clean);
            if (date.isBefore(LocalDate.now())) {
                throw new ValidationException("Travel date cannot be in the past.");
            }
        } catch (DateTimeParseException e) {
            throw new ValidationException("Invalid calendar date. Please enter a valid date.");
        }
    }
}
