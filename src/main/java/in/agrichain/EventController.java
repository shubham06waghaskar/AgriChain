package in.agrichain;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.regex.Pattern;

@Controller
class EventController {
    private final EventService events;
    EventController(EventService events) { this.events = events; }

    @PostMapping("/batches/{code}/events")
    String update(@PathVariable String code, @Valid @ModelAttribute("update") Forms.Update form,
                  BindingResult errors, @ModelAttribute(value="member", binding=false) Account member, RedirectAttributes flash) {
        if (!Pattern.matches("AC-[0-9A-F]{4,10}", code)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (errors.hasErrors()) {
            flash.addFlashAttribute("warning", "Check the event type, location, recipient email and note length.");
        } else {
            try {
                events.add(code, member, form);
                flash.addFlashAttribute("success","Event recorded. The trace has been updated.");
            } catch (IllegalArgumentException ex) {
                flash.addFlashAttribute("warning", ex.getMessage());
            }
        }
        return "redirect:/trace/" + code;
    }
}
