package inventory.utils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
public class HashingPassword {
    private static final PasswordEncoder encoder = new BCryptPasswordEncoder();//thuat toan bam
    public static String hashPassword(String rawPassword) {
        return encoder.encode(rawPassword);
    }
    public static boolean checkPassword(String rawPassword, String hashedPasswordFromDB) {
        return encoder.matches(rawPassword, hashedPasswordFromDB);
    }


}
