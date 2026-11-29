package sk.uniza.veterina.controller;

import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import sk.uniza.veterina.model.OptionItem;
import sk.uniza.veterina.repository.LookupRepository;
import sk.uniza.veterina.repository.LookupRepository.Kind;

@RestController
public class LookupController {
    private final LookupRepository repository;

    public LookupController(LookupRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/vyber/{kind}")
    public List<OptionItem> search(@PathVariable String kind, @RequestParam(defaultValue = "") String query) {
        if (query.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Kind lookup;
        try {
            lookup = Kind.valueOf(kind.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return repository.search(lookup, query);
    }
}
