package sk.uniza.veterina.controller;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sk.uniza.veterina.repository.VysetrenieRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/vysetrenia")
public class VysetrenieController {
    private final VysetrenieRepository repo;

    public VysetrenieController(VysetrenieRepository repo) {
        this.repo = repo;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "1") int page, Model model) {
        return CrudPagination.list(model, page, repo::findPage, "vysetrenie/list");
    }
    @GetMapping("/new") public String createForm() { return "vysetrenie/form"; }
    @PostMapping public String create(@RequestParam Long idZdravotnaKarta, @RequestParam Long idVeterinar,
                                      @RequestParam String datumCasVysetrenia, @RequestParam(required=false) String diagnoza,
                                      @RequestParam(required=false) String popisLiecby, @RequestParam BigDecimal teplotaC,
                                      @RequestParam Integer srdecnyTep, @RequestParam BigDecimal hmotnostKg,
                                      @RequestParam String zavaznost) {
        repo.insert(idZdravotnaKarta, idVeterinar, LocalDateTime.parse(datumCasVysetrenia), diagnoza, popisLiecby,
                teplotaC, srdecnyTep, hmotnostKg, zavaznost);
        return "redirect:/vysetrenia";
    }
    @GetMapping("/{id}/edit") public String editForm(@PathVariable Long id, Model m) { m.addAttribute("item", repo.findById(id)); return "vysetrenie/form"; }
    @PostMapping("/{id}") public String update(@PathVariable Long id, @RequestParam Long idZdravotnaKarta,
                                               @RequestParam Long idVeterinar, @RequestParam String datumCasVysetrenia,
                                               @RequestParam(required=false) String diagnoza,
                                               @RequestParam(required=false) String popisLiecby,
                                               @RequestParam BigDecimal teplotaC, @RequestParam Integer srdecnyTep,
                                               @RequestParam BigDecimal hmotnostKg, @RequestParam String zavaznost) {
        repo.update(id, idZdravotnaKarta, idVeterinar, LocalDateTime.parse(datumCasVysetrenia), diagnoza, popisLiecby,
                teplotaC, srdecnyTep, hmotnostKg, zavaznost);
        return "redirect:/vysetrenia";
    }
    @PostMapping("/{id}/delete") public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try { repo.delete(id); } catch (DataAccessException e) { ra.addFlashAttribute("error", "Vysetrenie nie je mozne zmazat, pretoze na neho odkazuju faktury alebo predpisy."); }
        return "redirect:/vysetrenia";
    }
}
