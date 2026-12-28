const byId = (id) => document.getElementById(id);
let tasks = [];
let filter = "all";

// Sends a request to the Java server. Every successful reply is the full, updated task list.
async function request(method, path = "", body) {
  try {
    const response = await fetch("/api/tasks" + path, { method, body });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error);
    tasks = data;
    byId("error").hidden = true;
    render();
    return true;
  } catch (error) {
    byId("error").textContent = error instanceof TypeError
      ? "Cannot reach the server. Check that it is still running."
      : error.message;
    byId("error").hidden = false;
    render();
    return false;
  }
}

function render() {
  const done = tasks.filter((t) => t.completed).length;
  const percent = tasks.length ? Math.round((done / tasks.length) * 100) : 0;
  byId("total").textContent = tasks.length;
  byId("pending").textContent = tasks.length - done;
  byId("completed").textContent = done;
  byId("percent").textContent = percent + "%";
  byId("bar").value = percent;

  const visible = tasks.filter((t) => filter === "all" || t.completed === (filter === "completed"));
  byId("list").replaceChildren(...visible.map(createRow));
  byId("empty").hidden = visible.length > 0;
  byId("empty").textContent = tasks.length ? `No ${filter} tasks.` : "No tasks yet. Add your first one above.";
}

function createRow(task) {
  const row = document.createElement("li");
  row.className = task.completed ? "done" : "";

  const checkbox = document.createElement("input");
  checkbox.type = "checkbox";
  checkbox.checked = task.completed;
  checkbox.addEventListener("change", () => request("PUT", `/${task.id}/toggle`));

  // textContent shows the title as plain text, so HTML typed by a user is never executed.
  const title = document.createElement("span");
  title.className = "title";
  title.textContent = task.title;
  const date = document.createElement("small");
  date.textContent = "Added " + task.createdAt;
  const text = document.createElement("span");
  text.className = "text";
  text.append(title, date);

  const label = document.createElement("label");
  label.append(checkbox, text);

  const remove = document.createElement("button");
  remove.textContent = "Delete";
  remove.setAttribute("aria-label", "Delete " + task.title);
  remove.addEventListener("click", () => request("DELETE", `/${task.id}`));

  row.append(label, remove);
  return row;
}

byId("add-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  if (await request("POST", "", byId("title").value)) byId("title").value = "";
  byId("title").focus();
});

document.querySelectorAll("nav button").forEach((button) => {
  button.addEventListener("click", () => {
    filter = button.dataset.filter;
    document.querySelectorAll("nav button").forEach((b) => b.setAttribute("aria-pressed", b === button));
    render();
  });
});

byId("host").textContent = location.host;
request("GET");
