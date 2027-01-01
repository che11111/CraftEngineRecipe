import type {SidebarsConfig} from '@docusaurus/plugin-content-docs';

function guide(zh: boolean): SidebarsConfig[string] {
  const suffix = zh ? '-zh' : '';
  const doc = (id: string) => `guide${suffix}/${id}`;
  const group = (label: string, ids: string[], collapsed = true) => ({
    type: 'category' as const,
    label,
    collapsed,
    items: ids.map(doc),
  });

  return [
    `intro${suffix}`,
    group(zh ? '开始使用' : 'Getting Started', [
      'requirements', 'getting-started', 'updating',
    ], false),
    group(zh ? '游戏内操作' : 'In-Game Guide', [
      'commands', 'search', 'categories', 'workstations', 'menus',
    ], false),
    group(zh ? '插件适配' : 'Integrations', [
      'extensions', 'integrations', 'source-options', 'recipe-data',
    ]),
    group(zh ? '自定义配方' : 'Custom Recipes', [
      'addresses', 'custom-recipes', 'layouts',
    ]),
    group('CER Web', ['web', 'web-settings', 'web-deployment']),
    group(zh ? '开发者指南' : 'Developers', ['api', 'extension-development']),
    `gallery${suffix}`,
    doc('troubleshooting'),
    doc('changelog'),
  ];
}

const sidebars: SidebarsConfig = {
  chineseSidebar: guide(true),
  englishSidebar: guide(false),
};

export default sidebars;
