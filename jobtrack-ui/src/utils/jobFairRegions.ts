import regionData from "../data/china-regions.json";

interface RegionNode {
  code: string;
  name: string;
  children?: RegionNode[];
}

export interface RegionOption {
  value: string;
  label: string;
  children?: RegionOption[];
}

const regions = regionData as RegionNode[];

const nameByCode = new Map<string, string>();

function indexRegion(nodes: RegionNode[]) {
  for (const node of nodes) {
    nameByCode.set(node.code, node.name);
    if (node.children) {
      indexRegion(node.children);
    }
  }
}

indexRegion(regions);

function toOptions(nodes: RegionNode[]): RegionOption[] {
  return nodes.map((node) => ({
    value: node.code,
    label: node.name,
    children: node.children ? toOptions(node.children) : undefined,
  }));
}

/** 省 / 市 / 区三级级联数据，value 使用行政区划代码。 */
export const regionOptions: RegionOption[] = toOptions(regions);

/** 把级联选择器返回的代码路径转换为后端保存的名称。 */
export function regionNames(codes: string[] | undefined | null) {
  const [province, city, district] = codes ?? [];
  return {
    province: province ? nameByCode.get(province) ?? "" : "",
    city: city ? nameByCode.get(city) ?? "" : "",
    district: district ? nameByCode.get(district) ?? "" : "",
  };
}

/** 编辑时把已有的省市区名称还原为级联选择器需要的代码路径。 */
export function regionCodes(province?: string, city?: string, district?: string): string[] | undefined {
  if (!province || !city || !district) {
    return undefined;
  }
  const provinceNode = regions.find((node) => node.name === province);
  if (!provinceNode) {
    return undefined;
  }
  const cityNode = provinceNode.children?.find((node) => node.name === city);
  if (!cityNode) {
    return undefined;
  }
  const districtNode = cityNode.children?.find((node) => node.name === district);
  if (!districtNode) {
    return undefined;
  }
  return [provinceNode.code, cityNode.code, districtNode.code];
}
