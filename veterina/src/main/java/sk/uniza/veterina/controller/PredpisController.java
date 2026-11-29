package sk.uniza.veterina.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import sk.uniza.veterina.repository.PredpisRepository;

import java.time.LocalDate;

@Controller
@RequestMapping("/predpisy")
public class PredpisController {
    private final PredpisRepository repo;
    public PredpisController(PredpisRepository repo) { this.repo = repo; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "1") int page, Model model) {
        return CrudPagination.list(model, page, repo::findPage, "predpis/list");
    }
    @GetMapping("/new") public String createForm() { return "predpis/form"; }
    @PostMapping public String create(@RequestParam Long idVysetrenie, @RequestParam String nazovLieku,
                                      @RequestParam(required=false) String datumOd, @RequestParam(required=false) String datumDo,
                                      @RequestParam(required=false) String poznamka) {
        repo.insert(idVysetrenie, nazovLieku, dateOrNull(datumOd), dateOrNull(datumDo), poznamka); return "redirect:/predpisy";
    }
    @GetMapping("/{id}/edit") public String editForm(@PathVariable Long id, Model m) { m.addAttribute("item", repo.findById(id)); return "predpis/form"; }
    @PostMapping("/{id}") public String update(@PathVariable Long id, @RequestParam Long idVysetrenie, @RequestParam String nazovLieku,
                                               @RequestParam(required=false) String datumOd, @RequestParam(required=false) String datumDo,
                                               @RequestParam(required=false) String poznamka) {
        repo.update(id, idVysetrenie, nazovLieku, dateOrNull(datumOd), dateOrNull(datumDo), poznamka); return "redirect:/predpisy";
    }
    private LocalDate dateOrNull(String value) { return value == null || value.isBlank() ? null : LocalDate.parse(value); }
    @PostMapping("/{id}/delete") public String delete(@PathVariable Long id) { repo.delete(id); return "redirect:/predpisy"; }
}
