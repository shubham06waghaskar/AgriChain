package in.agrichain;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.time.*;

@Controller
class BatchController {
    private final BatchService service;
    private final Clock clock;

    BatchController(BatchService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @GetMapping("/dashboard")
    String dashboard(@ModelAttribute(value="member", binding=false) Account member, Model model) {
        var rows = service.dashboard(member);
        model.addAttribute("rows", rows);
        model.addAttribute("inbox",rows.stream().filter(r -> r.waitingFor(member)).toList());
        model.addAttribute("networkCount",rows.stream().filter(r -> r.batch().isAnchored()).count());
        model.addAttribute("confirmedCount",rows.stream().filter(r -> r.proof().matches()).count());
        model.addAttribute("active", rows.stream().filter(r -> r.writableBy(member)).count());
        model.addAttribute("verified", rows.stream().filter(r -> r.check().valid()).count());
        return "dashboard";
    }

    @GetMapping("/batches/new")
    String form(Model model) {
        var today = LocalDate.now(clock);
        model.addAttribute("today", today);
        model.addAttribute("batch", new Forms.Batch("", null, today, ""));
        return "batch";
    }

    @PostMapping("/batches")
    String register(@Valid @ModelAttribute("batch") Forms.Batch form, BindingResult errors,
                    @ModelAttribute(value="member", binding=false) Account member, Model model, RedirectAttributes flash) {
        model.addAttribute("today", LocalDate.now(clock));
        if (errors.hasErrors()) return "batch";
        try {
            var batch = service.register(member, form);
            flash.addFlashAttribute("success", "Batch registered. Your QR label is ready.");
            return "redirect:/trace/" + batch.code;
        } catch (IllegalArgumentException ex) {
            model.addAttribute("warning", ex.getMessage());
            return "batch";
        }
    }
}
