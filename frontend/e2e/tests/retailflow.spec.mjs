import { test, expect } from "@playwright/test";
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";
const root = fileURLToPath(new URL("../../../", import.meta.url));
function cleanupTasks(ids) {
  if (!ids.length) return;
  execFileSync("python", ["-c", "import sys,json;sys.path.insert(0,'scripts');from smoke_test import cleanup;cleanup(json.load(sys.stdin))"],
    {cwd:root,input:JSON.stringify(ids),stdio:["pipe","pipe","pipe"],timeout:60000});
}

async function signIn(page, username) {
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Sign in", exact: true })).toBeVisible();
  if (username === "alex") await page.screenshot({path:"../../.local/browser-login.png",fullPage:true,timeout:15000});
  await page.getByLabel("Username").fill(username);
  await page.getByLabel("Password", { exact: true }).fill("Demo123!");
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await expect(
    page.getByRole("heading", {
      name: username === "alex" ? "Tasks" : "My tasks",
    }),
  ).toBeVisible();
}

test("production remotes, separate users, live personal notifications and task progress", async ({
  browser,
}) => {
  const managerContext = await browser.newContext(),
    mariaContext = await browser.newContext(),
    andreiContext = await browser.newContext();
  const ids=[], pending=[];
  try {
    const manager = await managerContext.newPage(),
      maria = await mariaContext.newPage(),
      andrei = await andreiContext.newPage();
    const remoteResponses = [];
    let managerSocketCloses = 0;
    manager.on("websocket", socket => socket.on("close", () => managerSocketCloses++));
    manager.on("response", (response) => {
      if (new URL(response.url()).pathname === "/api/tasks" && response.request().method() === "POST" && response.status() === 201)
        pending.push(response.json().then(task => ids.push(task.id)));
      if (response.url().includes("/mfe/"))
        remoteResponses.push({
          url: new URL(response.url()).pathname,
          status: response.status(),
        });
    });
    await signIn(manager, "alex");
    await signIn(maria, "maria");
    await signIn(andrei, "andrei");
    console.log('UI: three isolated logins verified');
    await maria.bringToFront();
    await maria.getByRole("button", { name: /^Notifications/ }).click();
    await expect(maria.getByText("Live updates connected")).toBeVisible();
    await maria.getByRole("button", { name: "Close", exact: true }).click();
    console.log('UI: authenticated personal STOMP connection verified');
    await maria.getByRole("combobox", {name:"Priority",exact:true}).selectOption("MEDIUM");
    await maria.getByRole("combobox", {name:"Category",exact:true}).selectOption("RESTOCKING");
    await expect(maria.getByText("Loading tasks…",{exact:true})).toHaveCount(0);
    const summary = (page, name) => page.locator(".stat").filter({has:page.locator("span",{hasText:new RegExp(`^${name}$`)})}).locator("strong");
    const mariaToDoBefore=Number(await summary(maria,"To do").innerText());
    const managerCompletedBefore=Number(await summary(manager,"Completed").innerText());
    const title = `Browser acceptance ${Date.now()}`;
    await manager.bringToFront();
    await manager
      .getByRole("button", { name: "Create task", exact: true })
      .click();
    console.log('UI: task editor opened');
    await manager.getByLabel("Title", { exact: true }).fill(title);
    await manager
      .getByLabel("Description")
      .fill("Created by the isolated browser acceptance scenario.");
    await manager
      .getByRole("dialog")
      .getByRole("combobox", { name: "Assignee", exact: true })
      .selectOption({ label: "Maria" });
    await manager
      .getByRole("button", { name: "Save task", exact: true })
      .click();
    console.log('UI: assigned task submitted');
    await expect(
      maria.getByRole("status").filter({ hasText: title }),
    ).toBeVisible({ timeout: 20000 });
    await expect(andrei.getByText(title)).toHaveCount(0);
    await maria.bringToFront();
    const card = maria.locator(".task-card").filter({ hasText: title });
    await expect(card).toBeVisible();
    await expect(summary(maria,"To do")).toHaveText(String(mariaToDoBefore+1));
    await expect(maria.getByRole("combobox",{name:"Priority",exact:true})).toHaveValue("MEDIUM");
    await expect(maria.getByRole("combobox",{name:"Category",exact:true})).toHaveValue("RESTOCKING");
    await card.getByRole("button", { name: "Start task", exact: true }).click();
    await card
      .getByRole("button", { name: "Complete task", exact: true })
      .click();
    await expect(card.getByText("Completed", { exact: true })).toBeVisible();
    console.log('UI: employee start and completion verified');
    await manager.bringToFront();
    await expect(
      manager.getByRole("status").filter({ hasText: title }),
    ).toBeVisible({ timeout: 20000 });
    await expect(manager.locator(".task-card").filter({hasText:title}).getByText("Completed",{exact:true})).toBeVisible();
    await expect(summary(manager,"Completed")).toHaveText(String(managerCompletedBefore+1));
    await manager.getByRole("link", { name: "Activity", exact: true }).click();
    await expect(
      manager.getByRole("heading", { name: "Activity history" }),
    ).toBeVisible();
    await manager.getByRole("button", { name: "Refresh", exact: true }).click();
    await expect(
      manager.locator(".timeline").getByText(title, { exact: true }).first(),
    ).toBeVisible();
    expect(
      remoteResponses.some(
        (r) => r.url === "/mfe/tasks/remoteEntry.js" && r.status === 200,
      ),
    ).toBeTruthy();
    console.log('UI: activity and production remote assets verified');
    await manager.screenshot({path:"../../.local/browser-activity.png",fullPage:true,timeout:15000});
    expect(
      remoteResponses.some(
        (r) => r.url === "/mfe/activity/remoteEntry.js" && r.status === 200,
      ),
    ).toBeTruthy();
    expect(
      remoteResponses.some(
        (r) => r.url.startsWith("/mfe/tasks/assets/") && r.status === 200,
      ),
    ).toBeTruthy();
    // Reconnect while another user acts: persisted REST inbox must reconcile missed pushes.
    await mariaContext.setOffline(true);
    await manager.getByRole("link", { name: "Tasks", exact: true }).click();
    await manager
      .getByRole("button", { name: "Create task", exact: true })
      .click();
    await manager.getByLabel("Title", { exact: true }).fill(title + " offline");
    await manager
      .getByRole("dialog")
      .getByRole("combobox", { name: "Assignee", exact: true })
      .selectOption({ label: "Maria" });
    await manager
      .getByRole("button", { name: "Save task", exact: true })
      .click();
    await mariaContext.setOffline(false);
    await maria.bringToFront();
    await maria.getByRole("button", { name: /^Notifications/ }).click();
    await expect(
      maria
        .locator("#inbox")
        .getByText("Assigned to you: " + title + " offline"),
    ).toBeVisible({ timeout: 25000 });
    const offlineNotification=maria.locator("#inbox li").filter({hasText:title+" offline"});
    await offlineNotification.getByRole("button",{name:"Mark read",exact:true}).click();
    await expect(offlineNotification.getByRole("button",{name:"Mark read",exact:true})).toHaveCount(0);
    await maria.getByRole("button",{name:"Close",exact:true}).click();
    await expect(maria.locator(".task-card").filter({hasText:title+" offline"})).toBeVisible();
    console.log('UI: offline inbox reconciliation and read state verified');
    await manager.bringToFront();
    await manager
      .getByRole("button", { name: "Sign out", exact: true })
      .click();
    await expect(
      manager.getByRole("heading", { name: "Sign in", exact:true }),
    ).toBeVisible();
    await expect.poll(() => managerSocketCloses).toBeGreaterThan(0);
    console.log('UI: complete workflow verified');
  } catch (error) {
    console.error('UI failure before cleanup:', error.message);
    throw error;
  } finally {
    await Promise.allSettled([managerContext.close(),mariaContext.close(),andreiContext.close()]);
    await Promise.all(pending);
    cleanupTasks(ids);
  }
});

test("STOMP rejects missing bearer CONNECT and arbitrary subscriptions", async ({
  page,
  request,
}) => {
  await page.goto("/");
  const login = await request.post("/api/auth/login", {
    data: { username: "maria", password: "Demo123!" },
  });
  const { token } = await login.json();
  async function probe(token, destination, send = false) {
    return page.evaluate(
      ({ token, destination, send }) =>
        new Promise((resolve) => {
          let connected = false;
          const socket = new WebSocket(`ws://${location.host}/ws`);
          const timer = setTimeout(() => {
            socket.close();
            resolve("timeout");
          }, 7000);
          socket.onopen = () =>
            socket.send(
              "CONNECT\naccept-version:1.2\nhost:localhost\n" +
                (token ? "Authorization:Bearer " + token + "\n" : "") +
                "\n\0",
            );
          socket.onmessage = (event) => {
            if (event.data.startsWith("ERROR")) {
              clearTimeout(timer);
              socket.close();
              resolve(connected ? "rejected-after-connect" : "rejected");
            }
            if (event.data.startsWith("CONNECTED") && destination) {
              connected = true;
              socket.send(
                (send ? "SEND" : "SUBSCRIBE\nid:test") + "\ndestination:" + destination + "\n\n\0",
              );
            }
          };
          socket.onclose = () => {
            clearTimeout(timer);
            resolve(connected ? "rejected-after-connect" : "rejected");
          };
        }),
      { token, destination, send },
    );
  }
  expect(await probe(null, null)).toBe("rejected");
  expect(await probe("invalid-token", null)).toBe("rejected");
  expect(await probe(token, "/topic/notifications")).toBe("rejected-after-connect");
  expect(
    await probe(
      token,
      "/user/00000000-0000-0000-0000-000000000003/queue/notifications",
    ),
  ).toBe("rejected-after-connect");
  expect(await probe(token, "/user/queue/notifications", true)).toBe("rejected-after-connect");
});

test("server disconnects an authenticated STOMP session when its JWT expires", async ({page}) => {
  await page.goto("/");
  const token=execFileSync("python",["-c","import sys;sys.path.insert(0,'scripts');from jwt_test_token import signed_token;print(signed_token(lifetime=12))"],{cwd:root,encoding:"utf8",timeout:30000}).trim();
  const result=await page.evaluate(token => new Promise(resolve => {
    const socket=new WebSocket(`ws://${location.host}/ws`);
    let connected=false;
    const timer=setTimeout(()=>{socket.close();resolve({timeout:true,connected});},20000);
    socket.onopen=()=>socket.send(`CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer ${token}\n\n\0`);
    socket.onmessage=event=>{if(event.data.startsWith("CONNECTED"))connected=true;};
    socket.onclose=event=>{clearTimeout(timer);resolve({connected,code:event.code});};
  }),token);
  expect(result).toEqual({connected:true,code:1008});
});

test("manager editing, filters, CSV download, delete confirmation, direct routes and responsive layout", async ({page,request}) => {
  const ids=[];
  try {
    await signIn(page,"alex");
    const errors=[];
    page.on("pageerror",error=>errors.push(error.message));
    await page.getByRole("button",{name:"Create task",exact:true}).click();
    const dialog=page.getByRole("dialog");
    await dialog.getByLabel("Title",{exact:true}).fill(`Browser management ${Date.now()}`);
    await dialog.getByRole("combobox",{name:"Category",exact:true}).selectOption("OTHER");
    await dialog.getByRole("combobox",{name:"Priority",exact:true}).selectOption("HIGH");
    await dialog.getByRole("combobox",{name:"Assignee",exact:true}).selectOption({label:"Elena"});
    const createdResponse=page.waitForResponse(r=>new URL(r.url()).pathname==="/api/tasks"&&r.request().method()==="POST");
    await dialog.getByRole("button",{name:"Save task",exact:true}).click();
    const task=await (await createdResponse).json(); ids.push(task.id);
    const card=page.locator(".task-card").filter({hasText:task.title});
    await expect(card).toBeVisible();
    await card.getByRole("button",{name:"Edit",exact:true}).click();
    await dialog.getByLabel("Title",{exact:true}).fill(task.title+" edited");
    await dialog.getByRole("combobox",{name:"Assignee",exact:true}).selectOption({label:"Maria"});
    await dialog.getByRole("button",{name:"Save task",exact:true}).click();
    await expect(card.getByText("Other · Maria",{exact:true})).toBeVisible();
    for (const [name,value] of [["Status","TODO"],["Priority","HIGH"],["Category","OTHER"]])
      await page.getByRole("combobox",{name,exact:true}).selectOption(value);
    await page.getByRole("combobox",{name:"Assignee",exact:true}).selectOption({label:"Maria"});
    await expect(page.getByText("Loading tasks…",{exact:true})).toHaveCount(0);
    await expect.poll(() => page.locator(".task-card").evaluateAll(cards => cards.every(card =>
      card.querySelector(".badge")?.textContent === "To do" &&
      card.querySelector(".priority")?.textContent?.trim() === "High priority" &&
      card.textContent?.includes("Other · Maria")))).toBeTruthy();
    await expect(card).toBeVisible();
    await page.screenshot({path:"../../.local/browser-tasks.png",fullPage:true,timeout:15000});
    await page.route("**/api/tasks/report?**",route=>route.fulfill({status:503,contentType:"text/html",body:"Gateway unavailable"}));
    await page.getByRole("button",{name:"Export CSV",exact:true}).click();
    await expect(page.getByRole("alert")).toHaveText("CSV export failed. Try again later.");
    await page.unroute("**/api/tasks/report?**");
    const download=page.waitForEvent("download");
    await page.getByRole("button",{name:"Export CSV",exact:true}).click();
    const csv=await download;
    expect(csv.suggestedFilename()).toBe("retailflow-tasks.csv");
    const stream=await csv.createReadStream();let text="";for await (const chunk of stream)text+=chunk.toString("utf8");
    expect(text).toContain(task.title+" edited");
    page.once("dialog",d=>d.dismiss());
    await card.getByRole("button",{name:"Delete",exact:true}).click();
    await expect(card).toBeVisible();
    page.once("dialog",d=>d.accept());
    await card.getByRole("button",{name:"Delete",exact:true}).click();
    await expect(card).toHaveCount(0);
    await page.getByRole("button",{name:"Create task",exact:true}).click();
    await page.keyboard.press("Escape");await expect(dialog).toHaveCount(0);
    await page.goto("/activity?taskId="+task.id);
    await expect(page.getByRole("heading",{name:"Sign in",exact:true})).toBeVisible();
    await page.getByLabel("Username").fill("alex");await page.getByLabel("Password",{exact:true}).fill("Demo123!");
    await page.getByRole("button",{name:"Sign in",exact:true}).click();
    await expect(page.getByRole("heading",{name:"Activity history"})).toBeVisible();
    await expect(page.getByLabel("Task ID")).toHaveValue(task.id);
    await expect(page.getByText("Loading activity…",{exact:true})).toHaveCount(0);
    await page.setViewportSize({width:390,height:844});
    await page.screenshot({path:"../../.local/browser-mobile.png",fullPage:true,timeout:15000});
    expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBeTruthy();
    expect(errors).toEqual([]);
    expect((await request.get("/mfe/tasks/assets/missing.js")).status()).toBe(404);
    await page.getByRole("button",{name:"Sign out",exact:true}).click();
    await signIn(page,"maria");
    expect(await page.getByRole("link",{name:"Activity",exact:true}).count()).toBe(0);
    await page.goto("/activity");
    await page.getByLabel("Username").fill("maria");await page.getByLabel("Password",{exact:true}).fill("Demo123!");
    await page.getByRole("button",{name:"Sign in",exact:true}).click();
    await expect(page.getByRole("heading",{name:"My tasks"})).toBeVisible();
  } finally { cleanupTasks(ids); }
});
