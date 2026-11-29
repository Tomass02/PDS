package sk.uniza.veterina.controller;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.uniza.veterina.repository.ZdravotnaKartaRepository;

import java.time.LocalDate;

@Controller
@RequestMapping("/karty")
public class ZdravotnaKartaController {
    private final ZdravotnaKartaRepository repo;
    public ZdravotnaKartaController(ZdravotnaKartaRepository repo) { this.repo = repo; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "1") int page, Model model) {
        return CrudPagination.list(model, page, repo::findPage, "karta/list");
    }
    @GetMapping("/new") public String createForm() { return "karta/form"; }
    @PostMapping public String create(@RequestParam Long idZviera, @RequestParam String datumZalozenia, @RequestParam(required=false) String poznamka) { repo.insert(idZviera, LocalDate.parse(datumZalozenia), poznamka); return "redirect:/karty"; }
    @GetMapping("/{id}/edit") public String editForm(@PathVariable Long id, Model m) { m.addAttribute("item", repo.findById(id)); return "karta/form"; }
    @PostMapping("/{id}") public String update(@PathVariable Long id, @RequestParam Long idZviera, @RequestParam String datumZalozenia, @RequestParam(required=false) String poznamka) { repo.update(id, idZviera, LocalDate.parse(datumZalozenia), poznamka); return "redirect:/karty"; }
    @PostMapping("/{id}/delete") public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try { repo.delete(id); } catch (DataAccessException e) { ra.addFlashAttribute("error", "Zdravotnu kartu nie je mozne zmazat, pretoze obsahuje vysetrenia."); }
        return "redirect:/karty";
    }
}
