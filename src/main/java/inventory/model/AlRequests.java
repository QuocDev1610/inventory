package inventory.model;
import javax.validation.constraints.NotBlank;

public class AlRequests {

    @NotBlank(message = "Nội dung câu hỏi không được để trống")
    private String message;

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}