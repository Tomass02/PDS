package sk.uniza.veterina.controller;

import java.time.Year;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import sk.uniza.veterina.repository.ReportRepository;
import sk.uniza.veterina.repository.StatisticalReports;

@Controller
public class ReportController {
    private static final int DEFAULT_REPORT_YEAR = 2025;

    private final ReportRepository repo;
    private final StatisticalReports statistics;

    public ReportController(ReportRepository repo, StatisticalReports statistics) {
        this.repo = repo;
        this.statistics = statistics;
    }

    @GetMapping("/report")
    public String index(Model model) {
        model.addAttribute("reports", statistics.definitions());
        return "report/index";
    }

    @GetMapping("/report/stat/{id}")
    public String statisticalReport(@PathVariable String id, @RequestParam(required = false) Integer year,
                                    @RequestParam(defaultValue = "1") int page, Model model) {
        var report = statistics.definitions().stream()
                .filter(definition -> definition.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int selectedYear = year != null ? year : DEFAULT_REPORT_YEAR;
        if (selectedYear < 2 || selectedYear > 9998) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rok musí byť v rozsahu 2 až 9998.");
        }
        model.addAttribute("year", selectedYear);
        model.addAttribute("firstPickerYear", 2000);
        model.addAttribute("lastPickerYear", Math.max(2027, Year.now().getValue() + 1));
        model.addAttribute("report", report);
        model.addAttribute("reportNumber", statistics.definitions().indexOf(report) + 3);
        if (id.equals("prilohy") || id.equals("najnovsie-vysetrenia")) {
            if (report.isYearly()) {
                model.addAttribute("paginationSuffix", "&year=" + selectedYear);
            }
            return CrudPagination.list(model, page, offset -> statistics.run(report, selectedYear, offset),
                    "report/statistical");
        }
        model.addAttribute("items", statistics.run(report, selectedYear, null));
        return "report/statistical";
    }

    @GetMapping("/report/object")
    public String objectReport(@RequestParam(defaultValue = "1") int page, Model model) {
        return CrudPagination.list(model, page, repo::objectReport, "report/object");
    }

    @GetMapping("/report/json-view")
    public String jsonReportView() {
        return "report/json";
    }

    @GetMapping(value = "/report/json", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public String jsonReport() {
        return repo.jsonReport();
    }
}
