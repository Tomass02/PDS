document.querySelectorAll("[data-record-lookup]").forEach((field) => {
    const input = field.querySelector("input[type=search]");
    const selectedId = field.querySelector("input[type=hidden]");
    const results = field.querySelector(".autocomplete-results");
    const status = field.querySelector("[role=status]");
    let timer;
    let request;

    function closeResults() {
        clearTimeout(timer);
        request?.abort();
        results.replaceChildren();
        status.textContent = "";
    }

    function select(option) {
        input.value = option.label;
        selectedId.value = option.id;
        input.setCustomValidity("");
        closeResults();
        input.focus();
    }

    async function search() {
        const current = new AbortController();
        request = current;
        const url = new URL(field.dataset.recordLookup, document.baseURI);
        url.searchParams.set("query", input.value.trim());
        try {
            const response = await fetch(url, { signal: current.signal });
            if (!response.ok) throw new Error("Search failed");
            const options = await response.json();
            if (current.signal.aborted) return;

            const buttons = options.map((option) => {
                const button = document.createElement("button");
                button.type = "button";
                button.className = "autocomplete-result";
                button.textContent = option.label;
                button.addEventListener("click", () => select(option));
                return button;
            });
            results.replaceChildren(...buttons);
            status.textContent = !buttons.length
                ? "Žiadne výsledky."
                : buttons.length === 20 ? "Zobrazuje sa 20 výsledkov. Hľadanie môžeš spresniť." : "";
        } catch (error) {
            if (!current.signal.aborted) {
                status.textContent = "Vyhľadávanie zlyhalo. Skús to znova.";
            }
        }
    }

    function scheduleSearch() {
        closeResults();
        timer = setTimeout(search, 250);
    }

    input.addEventListener("focus", () => {
        if (!selectedId.value) scheduleSearch();
    });
    input.addEventListener("input", () => {
        selectedId.value = "";
        input.setCustomValidity(input.value ? "Vyber záznam z výsledkov hľadania." : "");
        scheduleSearch();
    });
    field.addEventListener("focusout", (event) => {
        if (event.relatedTarget && !field.contains(event.relatedTarget)) closeResults();
    });
    document.addEventListener("pointerdown", (event) => {
        if (!field.contains(event.target)) closeResults();
    });
    field.addEventListener("keydown", (event) => {
        if (event.key === "Escape") {
            event.preventDefault();
            closeResults();
            input.focus();
        } else if (event.key === "ArrowDown" || event.key === "ArrowUp") {
            const buttons = [...results.querySelectorAll("button")];
            if (!buttons.length) return;
            event.preventDefault();
            const current = buttons.indexOf(document.activeElement);
            if (event.key === "ArrowDown") {
                buttons[Math.min(current + 1, buttons.length - 1)].focus();
            } else if (current > 0) {
                buttons[current - 1].focus();
            } else {
                input.focus();
            }
        } else if (event.key === "Enter" && event.target === input && !selectedId.value) {
            event.preventDefault();
            const first = results.querySelector("button");
            if (first && results.childElementCount === 1) first.click();
            else if (first) first.focus();
            else scheduleSearch();
        }
    });
});
