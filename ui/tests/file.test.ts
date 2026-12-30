import assert from "node:assert/strict";
import test from "node:test";
import { dataUriBytes, fileSizeKb, fitImageSize } from "../src/utils/file.ts";

test("fitImageSize 按最长边等比缩放且不放大", () => {
  assert.deepEqual(fitImageSize(512, 512, 256), { width: 256, height: 256 });
  assert.deepEqual(fitImageSize(800, 400, 256), { width: 256, height: 128 });
  assert.deepEqual(fitImageSize(300, 600, 64), { width: 32, height: 64 });
  assert.deepEqual(fitImageSize(100, 80, 256), { width: 100, height: 80 }, "小图保持原尺寸");
  assert.deepEqual(fitImageSize(0, 0, 256), { width: 1, height: 1 }, "异常尺寸兜底为 1×1");
});

test("dataUriBytes 正确估算 base64 解码字节数", () => {
  assert.equal(dataUriBytes("data:image/png;base64,AAAA"), 3);
  assert.equal(dataUriBytes("data:image/png;base64,AAA="), 2);
  assert.equal(dataUriBytes("data:image/png;base64,AA=="), 1);
  assert.equal(dataUriBytes("data:image/png;base64,"), 0);
  assert.equal(dataUriBytes(""), 0);
  assert.equal(dataUriBytes("data:text/plain,abcd"), 4, "非 base64 按原文字节数");
});

test("fileSizeKb 四舍五入且至少 1KB", () => {
  assert.equal(fileSizeKb(0), 1);
  assert.equal(fileSizeKb(1024 * 3), 3);
  assert.equal(fileSizeKb(1024 * 3 + 600), 4);
});
