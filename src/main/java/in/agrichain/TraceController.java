package in.agrichain;

import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class TraceController {
    private final Batches batches;
    private final BatchService service;
    private final QrService qr;

    TraceController(Batches batches, BatchService service, QrService qr) {
        this.batches = batches;
        this.service = service;
        this.qr = qr;
    }

    @GetMapping("/")
    String index(Model model) {
        var examples = batches.findBySampleTrueOrderByCodeAsc();
        model.addAttribute("samples", examples.stream().filter(b -> !b.isAnchored()).toList());
        examples.stream().filter(CropBatch::isAnchored).findFirst()
                .ifPresent(b -> model.addAttribute("ledgerExample", b));
        return "index";
    }

    @GetMapping("/trace")
    String lookup(@RequestParam(defaultValue="") String code, RedirectAttributes flash) {
        try {
            String id = qr.extract(code);
            if (batches.existsById(id)) return "redirect:/trace/" + id;
        } catch (IllegalArgumentException ignored) { }
        flash.addFlashAttribute("warning", "Batch not found. Check the ID on your label and try again.");
        return "redirect:/";
    }

    @GetMapping("/trace/{code}")
    String trace(@PathVariable String code, @ModelAttribute(value="member", binding=false) Account member, Model model) {
        var trace = service.trace(code);
        model.addAttribute("b", trace.batch());
        model.addAttribute("events", trace.events());
        model.addAttribute("check", trace.check());
        model.addAttribute("writable", trace.writableBy(member));
        model.addAttribute("respond",trace.waitingFor(member));
        model.addAttribute("proof",trace.proof());
        model.addAttribute("url", qr.url(trace.batch().code));
        return "trace";
    }

    @ResponseBody @GetMapping(value="/trace/{code}/qr.png", produces=MediaType.IMAGE_PNG_VALUE)
    byte[] qr(@PathVariable String code) {
        if (!batches.existsById(code)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return qr.generate(code);
    }

    @GetMapping("/scan")
    String scan() { return "scan"; }

    @PostMapping("/scan")
    String decode(@RequestParam MultipartFile photo, Model model) {
        try {
            String id = qr.scan(photo);
            if (batches.existsById(id)) return "redirect:/trace/" + id;
            model.addAttribute("warning", "This QR code refers to a batch outside this database.");
        } catch (IllegalArgumentException ex) {
            model.addAttribute("warning", ex.getMessage());
        }
        return "scan";
    }
}
