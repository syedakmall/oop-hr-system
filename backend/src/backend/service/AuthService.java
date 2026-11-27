package backend.service;

import backend.exception.InvalidInputException;
import backend.exception.InvalidLoginException;
import backend.repository.AdminRepository;

/**
 * Checks the HR Manager's username and password against data/admin.txt.
 */
public class AuthService {

    private final AdminRepository adminRepository;

    public AuthService(AdminRepository adminRepository) {
        this.adminRepository = adminRepository;
    }

    /**
     * @return the username when the login is correct
     * @throws InvalidInputException if a field is empty
     * @throws InvalidLoginException if the username or password is wrong
     */
    public String login(String username, String password) throws InvalidInputException, InvalidLoginException {
        if (username == null || username.trim().isEmpty() || password == null || password.isEmpty()) {
            throw new InvalidInputException("Please enter both username and password.");
        }
        boolean userOk = username.trim().equals(adminRepository.getUsername());
        boolean passOk = password.equals(adminRepository.getPassword());
        if (!userOk || !passOk) {
            // Same message for both cases so we don't reveal which part was wrong
            throw new InvalidLoginException("Incorrect username or password.");
        }
        return adminRepository.getUsername();
    }
}
