
document.addEventListener("DOMContentLoaded", function () {
    const form = document.getElementById("tripCreateForm");

    if (!form) return;

    const panels = [...form.querySelectorAll("[data-step]")];
    const indicators = [...form.querySelectorAll("[data-step-indicator]")];
    const previousButton = form.querySelector("[data-previous]");
    const nextButton = form.querySelector("[data-next]");
    const cancelLink = form.querySelector("[data-cancel]");

    let currentStep = 0;

    const typeInput = form.querySelectorAll('[name="tripType"]');
    const dateInput = form.querySelector("#tripDate");
    const shiftInput = form.querySelector("#shiftCode");
    const driverInput = form.querySelector("#driverId");
    const deliveryInput = form.querySelector("#deliveryId");
    const vehicleInput = form.querySelector("#vehicleId");

    const orderInputs = [
        ...form.querySelectorAll('input[name="orderIds"]')
    ];

    function selectedText(select) {
        if (!select || select.selectedIndex < 0) return "-";
        return select.options[select.selectedIndex].text || "-";
    }

    function selectedType() {
        const selected = form.querySelector('[name="tripType"]:checked');
        if (!selected) return "-";

        const label = selected.closest("label");
        return label?.querySelector("strong")?.textContent.trim() || selected.value;
    }

    function selectedOrders() {
        return orderInputs.filter(input => input.checked);
    }

    function updateSummary() {
        const selected = selectedOrders();

        const totalWeight = selected.reduce((sum, input) => {
            return sum + (Number(input.dataset.weight) || 0);
        }, 0);

        const vehicleOption = vehicleInput?.selectedOptions[0];
        const payload = vehicleOption?.dataset.payload;

        const type = selectedType();
        const date = dateInput?.value || "-";
        const shift = shiftInput?.value || "-";

        form.querySelectorAll("[data-selected-count], [data-summary-orders], [data-summary-stops], [data-review-orders]")
            .forEach(el => el.textContent = selected.length);

        form.querySelector("[data-summary-type]").textContent = type;
        form.querySelector("[data-summary-date]").textContent = date;
        form.querySelector("[data-summary-shift]").textContent = shift;
        form.querySelector("[data-summary-weight]").textContent =
            totalWeight.toFixed(2) + " kg";
        form.querySelector("[data-summary-payload]").textContent =
            payload ? Number(payload).toFixed(2) + " kg" : "-";

        form.querySelector("[data-review-type]").textContent = type;
        form.querySelector("[data-review-date]").textContent = date;
        form.querySelector("[data-review-shift]").textContent = shift;
        form.querySelector("[data-review-driver]").textContent = selectedText(driverInput);
        form.querySelector("[data-review-delivery]").textContent = selectedText(deliveryInput);
        form.querySelector("[data-review-vehicle]").textContent = selectedText(vehicleInput);
    }

    function showStep(step) {
        currentStep = step;

        panels.forEach((panel, index) => {
            const active = index === step;
            panel.hidden = !active;
            panel.classList.toggle("is-active", active);
        });

        indicators.forEach((indicator, index) => {
            indicator.classList.toggle("is-active", index === step);
            indicator.classList.toggle("is-complete", index < step);

            if (index === step) {
                indicator.setAttribute("aria-current", "step");
            } else {
                indicator.removeAttribute("aria-current");
            }
        });

        previousButton.hidden = step === 0;
        nextButton.hidden = step === panels.length - 1;
        cancelLink.hidden = step > 0;

        const nextLabels = [
            "Next: Select orders",
            "Next: Assign staff",
            "Next: Select vehicle",
            "Next: Review"
        ];

        if (step < panels.length - 1) {
            nextButton.textContent = nextLabels[step];
        }

        updateSummary();
    }

    function validateCurrentStep() {
        const panel = panels[currentStep];
        const requiredFields = [...panel.querySelectorAll("[required]")];

        for (const field of requiredFields) {
            if (field.type === "radio") {
                const group = panel.querySelectorAll(
                    `input[type="radio"][name="${field.name}"]`
                );

                if (![...group].some(item => item.checked)) {
                    field.reportValidity();
                    return false;
                }
            } else if (!field.checkValidity()) {
                field.reportValidity();
                return false;
            }
        }

        if (currentStep === 1 && selectedOrders().length === 0) {
            alert("Please select at least one shipment.");
            return false;
        }

        if (currentStep === 2 && driverInput.value === deliveryInput.value) {
            alert("Driver and Delivery must be different.");
            return false;
        }

        if (currentStep === 3) {
            const option = vehicleInput.selectedOptions[0];
            const capacity = Number(option?.dataset.payload || 0);

            const weight = selectedOrders().reduce((sum, input) => {
                return sum + (Number(input.dataset.weight) || 0);
            }, 0);

            if (weight > capacity) {
                alert("The selected shipments exceed the vehicle payload capacity.");
                return false;
            }
        }

        return true;
    }

    nextButton.addEventListener("click", function () {
        if (!validateCurrentStep()) return;
        showStep(Math.min(currentStep + 1, panels.length - 1));
    });

    previousButton.addEventListener("click", function () {
        showStep(Math.max(currentStep - 1, 0));
    });

    indicators.forEach((indicator, index) => {
        indicator.addEventListener("click", function () {
            if (index <= currentStep) {
                showStep(index);
            }
        });
    });

    form.addEventListener("change", updateSummary);

    form.addEventListener("submit", function (event) {
        if (currentStep !== panels.length - 1) {
            event.preventDefault();
            return;
        }

        if (!validateCurrentStep()) {
            event.preventDefault();
        }
    });

    showStep(0);
});
