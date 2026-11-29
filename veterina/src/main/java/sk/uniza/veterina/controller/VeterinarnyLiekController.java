package sk.uniza.veterina.controller;

import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import sk.uniza.veterina.repository.LiekRepository;

@RestController
public class VeterinarnyLiekController {
    private final LiekRepository repository;

    public VeterinarnyLiekController(LiekRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/veterinarne-lieky")
    public List<String> search(@RequestParam(defaultValue = "") String query) {
        String term = query.strip();
        if (term.length() < 2) {
            return List.of();
        }
        if (term.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        try {
            return repository.search(term);
        } catch (DataAccessException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Katalóg liekov na Obelixe je nedostupný.", e);
        }
    }
}
