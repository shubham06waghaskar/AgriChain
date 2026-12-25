const lookup = document.querySelector(".lookup");
lookup.addEventListener("submit", event => {
  event.preventDefault();
  const id = lookup.elements.code.value.trim().toUpperCase();
  const match = [...document.querySelectorAll(".sample")].find(node =>
    node.querySelector(".mono").textContent === id);
  if (match) location.assign(match.href);
  else {
    const notice = document.querySelector(".example");
    notice.setAttribute("role", "alert");
    notice.textContent = "Choose AC-1001, AC-1002 or AC-1003 for this demo.";
  }
});
