package in.agrichain;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.security.Principal;

@ControllerAdvice(annotations=Controller.class)
class WebSupport {
    private final AccountService accounts;
    WebSupport(AccountService accounts) { this.accounts = accounts; }

    @ModelAttribute("temporaryDemo")
    boolean temporaryDemo(@org.springframework.beans.factory.annotation.Value("${agrichain.temporary-demo:false}") boolean demo) {
        return demo;
    }

    @ModelAttribute(value="member", binding=false)
    Account member(Principal principal) { return accounts.current(principal); }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    String tooLarge(RedirectAttributes flash) {
        flash.addFlashAttribute("warning", "Choose a QR image smaller than 5 MB.");
        return "redirect:/scan";
    }
}
