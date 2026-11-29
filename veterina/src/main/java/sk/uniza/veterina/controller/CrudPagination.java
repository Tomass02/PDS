package sk.uniza.veterina.controller;

import java.util.List;
import java.util.function.LongFunction;
import org.springframework.ui.Model;

final class CrudPagination {
    private static final int PAGE_SIZE = 50;

    private CrudPagination() {}

    static String list(Model model, int requestedPage, LongFunction<? extends List<?>> load, String view) {
        int page = Math.max(1, requestedPage);
        long offset = (page - 1L) * PAGE_SIZE;
        List<?> rows = load.apply(offset);
        boolean hasNext = rows.size() > PAGE_SIZE;
        model.addAttribute("items", hasNext ? rows.subList(0, PAGE_SIZE) : rows);
        model.addAttribute("page", page);
        model.addAttribute("hasNextPage", hasNext);
        return view;
    }
}
