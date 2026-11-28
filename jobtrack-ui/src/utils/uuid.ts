/**
 * UUID 工具：统一从 uuid 包导出。
 * uuid 包的标准命名导出为 v4，这里以 uuidv4 别名暴露，调用处统一使用 uuidv4()。
 */
export { v4 as uuidv4 } from "uuid";
