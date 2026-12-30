import assert from "node:assert/strict";
import test from "node:test";
import {
  AI_MODEL_STORAGE_KEY,
  aiModelDisplayName,
  aiModelOptionLabel,
  normalizeAiModels,
  readStoredAiModel,
  resolveSelectedAiModel,
  writeStoredAiModel,
} from "../src/utils/aiModel.ts";

function memStorage(initial: Record<string, string> = {}) {
  const data = new Map(Object.entries(initial));
  return {
    data,
    getItem: (k: string) => (data.has(k) ? (data.get(k) as string) : null),
    setItem: (k: string, v: string) => void data.set(k, String(v)),
    removeItem: (k: string) => void data.delete(k),
  };
}

test("normalizeAiModels 过滤无效项、去重并推断默认模型", () => {
  const res = normalizeAiModels({
    models: [
      { name: " m1 ", label: "DeepSeek", provider: "deepseek", isDefault: false },
      { name: "m1", label: "重复", provider: "x", isDefault: false },
      { name: "", label: "空", provider: "", isDefault: false } as never,
      { name: "m2", label: "", provider: "", isDefault: true },
    ],
    defaultModel: "",
  });
  assert.equal(res.models.length, 2);
  assert.equal(res.models[0].name, "m1");
  assert.equal(res.models[0].label, "DeepSeek");
  assert.equal(res.models[1].label, "m2");
  assert.equal(res.defaultModel, "m2");
  assert.deepEqual(normalizeAiModels(null), { models: [], defaultModel: "" });
  assert.equal(normalizeAiModels({ models: [], defaultModel: " x " }).defaultModel, "x");
});

test("resolveSelectedAiModel 选择失效时回退默认（空串）", () => {
  const models = [{ name: "a", label: "A", provider: "", isDefault: false }];
  assert.equal(resolveSelectedAiModel("a", models), "a");
  assert.equal(resolveSelectedAiModel("gone", models), "");
  assert.equal(resolveSelectedAiModel("", models), "");
  assert.equal(resolveSelectedAiModel("  a ", models), "a");
});

test("readStoredAiModel / writeStoredAiModel 读写 localStorage 键", () => {
  const s = memStorage();
  assert.equal(readStoredAiModel(s), "");
  writeStoredAiModel("deepseek-chat", s);
  assert.equal(s.data.get(AI_MODEL_STORAGE_KEY), "deepseek-chat");
  assert.equal(readStoredAiModel(s), "deepseek-chat");
  writeStoredAiModel("  ", s);
  assert.equal(s.data.has(AI_MODEL_STORAGE_KEY), false);
  // 存储抛错时静默返回空串
  assert.equal(readStoredAiModel({ getItem: () => { throw new Error("x"); } }), "");
});

test("aiModelOptionLabel / aiModelDisplayName 展示文案", () => {
  const models = [
    { name: "a", label: "A 模型", provider: "deepseek", isDefault: true },
    { name: "b", label: "B 模型", provider: "", isDefault: false },
  ];
  assert.equal(aiModelOptionLabel(models[0]), "A 模型（deepseek） · 默认");
  assert.equal(aiModelOptionLabel(models[1]), "B 模型");
  assert.equal(aiModelDisplayName("b", models, "a"), "B 模型");
  assert.equal(aiModelDisplayName("", models, "a"), "默认模型（A 模型）");
  assert.equal(aiModelDisplayName("gone", models, ""), "默认模型");
});

test("共享选择 aiModelSelection：选择写入存储、失效模型回退默认并清存储", async () => {
  const store = new Map<string, string>();
  (globalThis as { localStorage?: unknown }).localStorage = {
    getItem: (k: string) => (store.has(k) ? (store.get(k) as string) : null),
    setItem: (k: string, v: string) => void store.set(k, String(v)),
    removeItem: (k: string) => void store.delete(k),
  };
  try {
    // 存储需在模块首次加载前就绪（aiModelSelection 初始值读取存储）
    const shared = await import("../src/stores/aiModel.ts");
    const models = [
      { name: "a", label: "A", provider: "", isDefault: true },
      { name: "b", label: "B", provider: "", isDefault: false },
    ];

    // 选择非默认模型：共享状态与存储同步写入；页面设计与站点设计读的是同一个 aiModelSelection
    shared.setAiModelSelection("b", models);
    assert.equal(shared.aiModelSelection.value, "b");
    assert.equal(store.get(AI_MODEL_STORAGE_KEY), "b");

    // 选择默认模型：清空共享状态并移除存储项
    shared.setAiModelSelection("", models);
    assert.equal(shared.aiModelSelection.value, "");
    assert.equal(store.has(AI_MODEL_STORAGE_KEY), false);

    // 未知模型名被忽略（回退默认）
    shared.setAiModelSelection("ghost", models);
    assert.equal(shared.aiModelSelection.value, "");
    assert.equal(store.has(AI_MODEL_STORAGE_KEY), false);

    // 选中的模型被禁用（列表里不存在）时，同步后回退默认并清存储
    shared.setAiModelSelection("b", models);
    shared.syncAiModelSelection([models[0]]);
    assert.equal(shared.aiModelSelection.value, "");
    assert.equal(store.has(AI_MODEL_STORAGE_KEY), false);
    // 仍存在时保持不变
    shared.setAiModelSelection("a", models);
    shared.syncAiModelSelection(models);
    assert.equal(shared.aiModelSelection.value, "a");
    assert.equal(store.get(AI_MODEL_STORAGE_KEY), "a");
  } finally {
    delete (globalThis as { localStorage?: unknown }).localStorage;
  }
});
