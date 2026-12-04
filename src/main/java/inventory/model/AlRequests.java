package inventory.model;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

public class AlRequests {

    @NotBlank(message = "Nội dung câu hỏi không được để trống")
    @Size(max = 1000, message = "Nội dung câu hỏi tối đa 1000 ký tự")
    private String message;

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}