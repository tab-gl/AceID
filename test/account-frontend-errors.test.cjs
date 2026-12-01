"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const read = (...parts) => fs.readFileSync(path.join(__dirname, "..", ...parts), "utf8");

test("subscription and payment surfaces are absent", () => {
  const config = JSON.parse(read("vercel.json"));
  assert.equal(
    config.rewrites.find((r) => r.source === "/account/subscription"),
    undefined,
    "the subscription rewrite must stay removed",
  );
  assert.doesNotMatch(read("api", "[...path].js"), /\/api\/subscription/);
});
