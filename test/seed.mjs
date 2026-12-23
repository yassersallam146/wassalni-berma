// node seed.mjs driver | request
const A = "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts", D = "http://127.0.0.1:8080/v1/projects/wassalni-tanta/databases/(default)/documents/";
const v = x => x === null ? { nullValue: null } : typeof x === "string" ? { stringValue: x } : typeof x === "boolean" ? { booleanValue: x } : typeof x === "number" ? (Number.isInteger(x) ? { integerValue: String(x) } : { doubleValue: x }) : { mapValue: { fields: f(x) } };
const f = o => Object.fromEntries(Object.entries(o).map(([k, x]) => [k, v(x)]));
const put = async (p, o) => { const r = await fetch(D + p, { method: "PATCH", headers: { Authorization: "Bearer owner", "content-type": "application/json" }, body: JSON.stringify({ fields: f(o) }) }); if (!r.ok) throw new Error(await r.text()); };
if (process.argv[2] === "driver") {
  const r = await (await fetch(A + ":signUp?key=x", { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify({ email: "01000000001@wassalni-tanta.web.app", password: "123456", returnSecureToken: true }) })).json();
  await put("drivers/" + r.localId, { name: "محمود", phone: "01000000001", age: 28, plate: "أ ب ج 1234", note: "", wa: true, thumb: "", available: true, active: true, createdAt: 1 });
  console.log("driver", r.localId);
} else {
  await put("requests/r" + Date.now(), { customerId: "c1", customerName: "أحمد", from: { kind: "map", lat: 30.79, lng: 31, text: "قدام المحطة" }, to: { kind: "street", text: "شارع البحر" }, when: "now", until: Date.now() + 2700000, note: "", status: "open", driverId: null, createdAt: Date.now() });
  console.log("request sent");
}
