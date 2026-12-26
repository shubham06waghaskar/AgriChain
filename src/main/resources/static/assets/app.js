"use strict";
const select = document.querySelector("#event-type");
if (select) {
  const label = document.querySelector("#recipient");
  function showRecipient() {
    const handoff = select.value === "HANDOFF";
    label.hidden = !handoff;
    label.querySelector("input").disabled = !handoff;
    label.querySelector("input").required = handoff;
  }
  select.addEventListener("change", showRecipient);
  showRecipient();
}
const filter = document.querySelector("#filter");
filter?.addEventListener("input", () => {
  let visible = 0;
  document.querySelectorAll(".ledger-row").forEach(row => {
    row.hidden = !row.textContent.toLowerCase().includes(filter.value.toLowerCase().trim());
    if (!row.hidden) visible++;
  });
  document.querySelector("#no-match").hidden = !!visible;
});
document.querySelector("#print")?.addEventListener("click", () => window.print());
const copy = document.querySelector("#copy");
copy?.addEventListener("click", async () => {
  const url = location.href.split("#")[0];
  try {
    await navigator.clipboard.writeText(url);
    const original = copy.innerHTML;
    copy.disabled = true;
    copy.textContent = "Link copied";
    setTimeout(() => { copy.innerHTML = original; copy.disabled = false; }, 2000);
  } catch {
    window.prompt("Copy this trace link", url);
  }
});

// Refresh a pending read-only trace a few times without resubmitting a form.
if (document.querySelector('.fabric-panel[data-proof="Pending"]')) {
  const url = new URL(location.href);
  const count = Number(url.searchParams.get("poll") || "0");
  if (Number.isInteger(count) && count >= 0 && count < 10) {
    setTimeout(() => {
      if (document.hidden) return;
      url.searchParams.set("poll", String(count + 1));
      location.replace(url.href);
    }, 5000);
  }
}
