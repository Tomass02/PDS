package sk.uniza.veterina.controller;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.uniza.veterina.repository.MajitelRepository;

@Controller
@RequestMapping("/majitelia")
public class MajitelController {
    private final MajitelRepository repo;
    public MajitelController(MajitelRepository repo) { this.repo = repo; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "1") int page, Model model) {
        return CrudPagination.list(model, page, repo::findPage, "majitel/list");
    }
    @GetMapping("/new") public String createForm() { return "majitel/form"; }
    @PostMapping public String create(@RequestParam Long idOsoba, @RequestParam String ulica, @RequestParam String mesto,
                                      @RequestParam String psc, @RequestParam String stat) {
        repo.insert(idOsoba, ulica, mesto, psc, stat); return "redirect:/majitelia";
    }
    @GetMapping("/{id}/edit") public String editForm(@PathVariable Long id, Model m) {
        m.addAttribute("item", repo.findById(id)); return "majitel/form";
    }
    @PostMapping("/{id}") public String update(@PathVariable Long id, @RequestParam Long idOsoba, @RequestParam String ulica,
                                               @RequestParam String mesto, @RequestParam String psc, @RequestParam String stat) {
        repo.update(id, idOsoba, ulica, mesto, psc, stat); return "redirect:/majitelia";
    }
    @PostMapping("/{id}/delete") public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try { repo.delete(id); } catch (DataAccessException e) { ra.addFlashAttribute("error", "Majitela nie je mozne zmazat, pretoze na neho odkazuju ine zaznamy."); }
        return "redirect:/majitelia";
    }
}
