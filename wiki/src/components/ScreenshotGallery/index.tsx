import React, {useCallback, useEffect, useRef, useState} from 'react';
import useBaseUrl from '@docusaurus/useBaseUrl';
import styles from './styles.module.css';

type Locale = 'zh' | 'en';

type LocalizedText = Record<Locale, string>;

type ImageCredit = 'cer' | 'farmers-delight' | 'minecraft';

type GalleryImage = {
  src: string;
  title: LocalizedText;
  description: LocalizedText;
  credit?: ImageCredit;
  hideCreditBadge?: boolean;
};

type GallerySection = {
  id: string;
  title: LocalizedText;
  description: LocalizedText;
  defaultCredit: ImageCredit;
  images: GalleryImage[];
};

type ScreenshotGalleryProps = {
  locale: Locale;
};

const gallerySections: GallerySection[] = [
  {
    id: 'ui-and-management',
    title: {
      zh: '管理、搜索与适配页面',
      en: 'Management, Search, and Integration Pages',
    },
    description: {
      zh: '这些页面用于管理分类、检查搜索结果，以及启用插件和资源包适配。',
      en: 'These pages manage categories, show search results, and enable plugin or resource-pack integrations.',
    },
    defaultCredit: 'cer',
    images: [
      {
        src: '/img/gallery/core/manage-overview.png',
        title: {
          zh: '分类管理首页',
          en: 'Category manager overview',
        },
        description: {
          zh: '查看已应用分类、未应用命名空间和常用管理入口。',
          en: 'Overview of applied categories, unapplied namespaces, and common management actions.',
        },
      },
      {
        src: '/img/gallery/core/manage-editor.png',
        title: {
          zh: '分类与规则编辑',
          en: 'Category and rule editor',
        },
        description: {
          zh: '在游戏内调整顺序、可见性、隐藏规则和按钮。',
          en: 'Edit order, visibility, hiding rules, and buttons in game.',
        },
      },
      {
        src: '/img/gallery/core/search-results.png',
        hideCreditBadge: true,
        title: {
          zh: '配方搜索',
          en: 'Recipe search',
        },
        description: {
          zh: '按名称、物品 ID、翻译键或拼音查找物品与配方。',
          en: 'Find items and recipes by name, item ID, translation key, or pinyin.',
        },
      },
      {
        src: '/img/gallery/core/integrations-plugins.png',
        hideCreditBadge: true,
        title: {
          zh: '插件适配',
          en: 'Plugin integrations',
        },
        description: {
          zh: 'CER 检测到支持插件后，可在这里启用对应适配。',
          en: 'Enable supported plugins after CER detects them.',
        },
      },
      {
        src: '/img/gallery/core/integrations-resource-packs.png',
        hideCreditBadge: true,
        title: {
          zh: '资源包适配',
          en: 'Resource-pack integrations',
        },
        description: {
          zh: 'CER 检测到支持的CE资源包后，可在这里启用对应适配。',
          en: 'CER lists supported CE resource packs here so you can enable their integrations.',
        },
      },
    ],
  },
  {
    id: 'menu-styles',
    title: {
      zh: 'CER 内置界面',
      en: 'Built-in CER Interfaces',
    },
    description: {
      zh: '同一套配方数据可通过四种内置样式浏览；玩家可从主菜单切换已启用的样式。',
      en: 'Browse the same recipe data in four built-in styles. Players can switch between enabled styles from the main menu.',
    },
    defaultCredit: 'cer',
    images: [
      {
        src: '/img/gallery/menu-styles/menu-style-cute.png',
        title: {
          zh: 'CER 可爱风格界面（默认）',
          en: 'CER Cute Style Interface (default)',
        },
        description: {
          zh: '按合成器分类的默认菜单布局。',
          en: 'Default workstation-based layout.',
        },
      },
      {
        src: '/img/gallery/menu-styles/menu-style-rough.png',
        title: {
          zh: 'CER 粗糙风格界面',
          en: 'CER Rough Style Interface',
        },
        description: {
          zh: '按合成器分类的粗版界面布局。',
          en: 'Rough workstation-based interface layout.',
        },
      },
      {
        src: '/img/gallery/menu-styles/menu-style-vanilla.png',
        title: {
          zh: 'CER 原版风格界面',
          en: 'CER Vanilla Style Interface',
        },
        description: {
          zh: '按物品种类分类的原版材质界面。',
          en: 'Vanilla-material interface with an item-category layout.',
        },
      },
      {
        src: '/img/gallery/menu-styles/menu-style-map.png',
        title: {
          zh: 'CER 地图风格界面',
          en: 'CER Map Style Interface',
        },
        description: {
          zh: '按合成器分类的地图界面布局。',
          en: 'Map-style workstation interface layout.',
        },
      },
    ],
  },
  {
    id: 'vanilla-recipe-pages',
    title: {
      zh: 'Minecraft 原版合成器配方页',
      en: 'Minecraft Workstation Recipe Pages',
    },
    description: {
      zh: '这些图片分别展示 Minecraft 锻造台和耕地对应的合成器配方页面。',
      en: 'These images show recipe pages for the corresponding Minecraft workstation: smithing table or farmland.',
    },
    defaultCredit: 'minecraft',
    images: [
      {
        src: '/img/gallery/vanilla/minecraft-smithing-table.png',
        title: {
          zh: '原版·锻造台',
          en: 'Smithing table (native Minecraft)',
        },
        description: {
          zh: 'Minecraft 锻造台合成器的配方页面。',
          en: 'Recipe page for the Minecraft smithing-table workstation.',
        },
      },
      {
        src: '/img/gallery/vanilla/minecraft-farmland.png',
        credit: 'cer',
        title: {
          zh: '原版·耕地',
          en: 'Farmland page (rendered by CER)',
        },
        description: {
          zh: 'Minecraft 耕地合成器的配方页面。',
          en: 'Recipe page for the Minecraft farmland workstation.',
        },
      },
    ],
  },
  {
    id: 'farmers-delight',
    title: {
      zh: "Farmer's Delight（农夫乐事）",
      en: "Farmer's Delight",
    },
    description: {
      zh: "这些图片分别展示农夫乐事各设备合成器的配方页面。煎锅页面使用 CER 专用贴图，其余页面来自农夫乐事自身界面。",
      en: "Each image shows a recipe page for its corresponding Farmer's Delight workstation. The skillet uses a dedicated CER texture; the other pages come from Farmer's Delight.",
    },
    defaultCredit: 'farmers-delight',
    images: [
      {
        src: '/img/gallery/farmers-delight/cooking-pot.png',
        title: {
          zh: '烹饪锅',
          en: 'Cooking pot',
        },
        description: {
          zh: '农夫乐事烹饪锅合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight cooking-pot workstation.",
        },
      },
      {
        src: '/img/gallery/farmers-delight/cutting-board.png',
        title: {
          zh: '砧板',
          en: 'Cutting board',
        },
        description: {
          zh: '农夫乐事砧板合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight cutting-board workstation.",
        },
      },
      {
        src: '/img/gallery/farmers-delight/ingredient-bowl.png',
        title: {
          zh: '配料盆',
          en: 'Ingredient bowl',
        },
        description: {
          zh: '农夫乐事配料盆合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight ingredient-bowl workstation.",
        },
      },
      {
        src: '/img/gallery/farmers-delight/fermentation-barrel.png',
        title: {
          zh: '发酵桶',
          en: 'Fermentation barrel',
        },
        description: {
          zh: '农夫乐事发酵桶合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight fermentation-barrel workstation.",
        },
      },
      {
        src: '/img/gallery/farmers-delight/grill.png',
        title: {
          zh: '烧烤架',
          en: 'Grill',
        },
        description: {
          zh: '农夫乐事烧烤架合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight grill workstation.",
        },
      },
      {
        src: '/img/gallery/farmers-delight/special-recipes.png',
        title: {
          zh: '特殊配方',
          en: 'Special recipes',
        },
        description: {
          zh: '农夫乐事特殊配方合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight special-recipe workstation.",
        },
      },
      {
        src: '/img/gallery/farmers-delight/skillet.png',
        credit: 'cer',
        title: {
          zh: '煎锅',
          en: 'Skillet',
        },
        description: {
          zh: '农夫乐事煎锅合成器的配方页面。',
          en: "Recipe page for the Farmer's Delight skillet workstation.",
        },
      },
    ],
  },
  {
    id: 'custom-crops',
    title: {
      zh: 'CustomCrops（星露谷种植）',
      en: 'CustomCrops',
    },
    description: {
      zh: '这些图片分别展示星露谷种植的普通、下界和末地种植盆合成器配方页面。',
      en: 'Each image shows a CustomCrops recipe page for the standard, Nether, or End planter workstation.',
    },
    defaultCredit: 'cer',
    images: [
      {
        src: '/img/gallery/custom-crops/planter.png',
        title: {
          zh: '种植盆',
          en: 'Planter',
        },
        description: {
          zh: 'CustomCrops 种植盆合成器的配方页面。',
          en: 'Recipe page for the CustomCrops standard planter workstation.',
        },
      },
      {
        src: '/img/gallery/custom-crops/nether-planter.png',
        title: {
          zh: '下界种植盆',
          en: 'Nether planter',
        },
        description: {
          zh: 'CustomCrops 下界种植盆合成器的配方页面。',
          en: 'Recipe page for the CustomCrops Nether planter workstation.',
        },
      },
      {
        src: '/img/gallery/custom-crops/end-planter.png',
        title: {
          zh: '末地种植盆',
          en: 'End planter',
        },
        description: {
          zh: 'CustomCrops 末地种植盆合成器的配方页面。',
          en: 'Recipe page for the CustomCrops End planter workstation.',
        },
      },
    ],
  },
  {
    id: 'kaleidoscope-cookery',
    title: {
      zh: 'Kaleidoscope Cookery（森罗物语）',
      en: 'Kaleidoscope Cookery',
    },
    description: {
      zh: '这些图片分别展示森罗物语各设备合成器的配方页面，并使用 CER 专用贴图。',
      en: 'Each image shows a recipe page for its corresponding Kaleidoscope Cookery workstation, using a dedicated CER texture.',
    },
    defaultCredit: 'cer',
    images: [
      {
        src: '/img/gallery/kaleidoscope-cookery/stockpot.png',
        title: {
          zh: '高汤锅',
          en: 'Stockpot',
        },
        description: {
          zh: '森罗物语高汤锅合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery stockpot workstation.',
        },
      },
      {
        src: '/img/gallery/kaleidoscope-cookery/shawarma-grill.png',
        title: {
          zh: '沙威玛烤架',
          en: 'Shawarma grill',
        },
        description: {
          zh: '森罗物语沙威玛烤架合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery shawarma-grill workstation.',
        },
      },
      {
        src: '/img/gallery/kaleidoscope-cookery/wok.png',
        title: {
          zh: '炒锅',
          en: 'Wok',
        },
        description: {
          zh: '森罗物语炒锅合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery wok workstation.',
        },
      },
      {
        src: '/img/gallery/kaleidoscope-cookery/millstone.png',
        title: {
          zh: '石磨',
          en: 'Millstone',
        },
        description: {
          zh: '森罗物语石磨合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery millstone workstation.',
        },
      },
      {
        src: '/img/gallery/kaleidoscope-cookery/cutting-board.png',
        title: {
          zh: '砧板',
          en: 'Cutting board',
        },
        description: {
          zh: '森罗物语砧板合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery cutting-board workstation.',
        },
      },
      {
        src: '/img/gallery/kaleidoscope-cookery/teapot.png',
        title: {
          zh: '茶壶',
          en: 'Teapot',
        },
        description: {
          zh: '森罗物语茶壶合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery teapot workstation.',
        },
      },
      {
        src: '/img/gallery/kaleidoscope-cookery/steamer.png',
        title: {
          zh: '蒸笼',
          en: 'Steamer',
        },
        description: {
          zh: '森罗物语蒸笼合成器的配方页面。',
          en: 'Recipe page for the Kaleidoscope Cookery steamer workstation.',
        },
      },
    ],
  },
];

const gallerySectionOrder = [
  'menu-styles',
  'ui-and-management',
  'vanilla-recipe-pages',
  'farmers-delight',
  'custom-crops',
  'kaleidoscope-cookery',
];

const orderedGallerySections = gallerySectionOrder.map((id) => {
  const section = gallerySections.find((item) => item.id === id);

  if (!section) {
    throw new Error(`Missing screenshot gallery section: ${id}`);
  }

  return section;
});

const pageCopy: Record<
  Locale,
  {
    intro: string;
    imageCount: string;
    quickLinksLabel: string;
    openImage: string;
    closeImage: string;
    lightboxLabel: string;
    creditLabels: Record<ImageCredit, string>;
  }
> = {
  zh: {
    intro:
      '以下截图来自实际游戏界面，按常用管理功能、菜单样式和内容来源分类。点击任意图片可查看原图。',
    imageCount: '共 28 张截图',
    quickLinksLabel: '图库分类',
    openImage: '在模态框中查看大图',
    closeImage: '关闭大图',
    lightboxLabel: '图片预览',
    creditLabels: {
      cer: 'CER 制作',
      'farmers-delight': "Farmer's Delight 界面",
      minecraft: 'Minecraft 原生',
    },
  },
  en: {
    intro:
      'These screenshots come from the in-game interface and are grouped by management feature, menu style, and content source. Select any image to open the full-size version.',
    imageCount: '28 screenshots',
    quickLinksLabel: 'Gallery sections',
    openImage: 'Open full-size image in a modal',
    closeImage: 'Close image preview',
    lightboxLabel: 'Image preview',
    creditLabels: {
      cer: 'Made by CER',
      'farmers-delight': "Farmer's Delight UI",
      minecraft: 'Native Minecraft',
    },
  },
};

type SelectedImage = {
  alt: string;
  credit: ImageCredit;
  creditLabel: string;
  description: string;
  imageUrl: string;
  showCreditBadge: boolean;
  title: string;
};

type GalleryCardProps = {
  credit: ImageCredit;
  creditLabel: string;
  image: GalleryImage;
  locale: Locale;
  onOpen: (image: SelectedImage) => void;
  openImageLabel: string;
  showCreditBadge: boolean;
};

function GalleryCard({
  credit,
  creditLabel,
  image,
  locale,
  onOpen,
  openImageLabel,
  showCreditBadge,
}: GalleryCardProps): React.ReactElement {
  const imageUrl = useBaseUrl(image.src);
  const title = image.title[locale];
  const description = image.description[locale];

  return (
    <figure className={styles.card} data-credit={credit}>
      <button
        type="button"
        className={styles.imageButton}
        onClick={() =>
          onOpen({
            alt: `${title} — ${description}`,
            credit,
            creditLabel,
            description,
            imageUrl,
            showCreditBadge,
            title,
          })
        }
        aria-label={`${title}${showCreditBadge ? `, ${creditLabel}` : ''}: ${openImageLabel}`}>
        <img
          className={styles.image}
          src={imageUrl}
          alt={`${title} — ${description}`}
          loading="lazy"
          decoding="async"
        />
        {showCreditBadge && (
          <span className={styles.creditBadge}>{creditLabel}</span>
        )}
      </button>
      <figcaption className={styles.caption}>
        <strong>{title}</strong>
        <span>{description}</span>
      </figcaption>
    </figure>
  );
}

type ImageLightboxProps = {
  closeLabel: string;
  dialogLabel: string;
  image: SelectedImage | null;
  onClose: () => void;
};

function ImageLightbox({
  closeLabel,
  dialogLabel,
  image,
  onClose,
}: ImageLightboxProps): React.ReactElement | null {
  const closeButtonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!image) {
      return undefined;
    }

    const previouslyFocused = document.activeElement as HTMLElement | null;
    const previousOverflow = document.body.style.overflow;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        onClose();
      }

      if (event.key === 'Tab') {
        event.preventDefault();
        closeButtonRef.current?.focus();
      }
    };

    document.body.style.overflow = 'hidden';
    document.addEventListener('keydown', handleKeyDown);
    closeButtonRef.current?.focus();

    return () => {
      document.body.style.overflow = previousOverflow;
      document.removeEventListener('keydown', handleKeyDown);
      previouslyFocused?.focus();
    };
  }, [image, onClose]);

  if (!image) {
    return null;
  }

  return (
    <div
      className={styles.lightbox}
      role="presentation"
      onMouseDown={(event) => {
        if (event.currentTarget === event.target) {
          onClose();
        }
      }}>
      <div
        className={styles.lightboxDialog}
        role="dialog"
        aria-modal="true"
        aria-labelledby="gallery-lightbox-title">
        <button
          ref={closeButtonRef}
          type="button"
          className={styles.lightboxClose}
          onClick={onClose}
          aria-label={closeLabel}>
          ×
        </button>
        <div className={styles.lightboxImageFrame} data-credit={image.credit}>
          {image.showCreditBadge && (
            <span className={styles.lightboxCreditBadge}>
              {image.creditLabel}
            </span>
          )}
          <img
            className={styles.lightboxImage}
            src={image.imageUrl}
            alt={image.alt}
          />
        </div>
        <div className={styles.lightboxCaption}>
          <strong id="gallery-lightbox-title">{image.title}</strong>
          <span>{image.description}</span>
        </div>
        <span className={styles.srOnly}>{dialogLabel}</span>
      </div>
    </div>
  );
}

export default function ScreenshotGallery({
  locale,
}: ScreenshotGalleryProps): React.ReactElement {
  const copy = pageCopy[locale];
  const [selectedImage, setSelectedImage] = useState<SelectedImage | null>(
    null,
  );
  const closeLightbox = useCallback(() => setSelectedImage(null), []);

  return (
    <div className={styles.galleryPage}>
      <p className={styles.lead}>{copy.intro}</p>
      <p className={styles.count}>{copy.imageCount}</p>

      <nav className={styles.quickLinks} aria-label={copy.quickLinksLabel}>
        {orderedGallerySections.map((section) => (
          <a key={section.id} href={`#${section.id}`}>
            {section.title[locale]}
          </a>
        ))}
      </nav>

      {orderedGallerySections.map((section) => (
        <section className={styles.section} key={section.id}>
          <h2 id={section.id}>{section.title[locale]}</h2>
          <p className={styles.sectionDescription}>
            {section.description[locale]}
          </p>
          <div className={styles.grid}>
            {section.images.map((image) => {
              const credit = image.credit ?? section.defaultCredit;
              const showCreditBadge = !image.hideCreditBadge;

              return (
                <GalleryCard
                  credit={credit}
                  creditLabel={copy.creditLabels[credit]}
                  image={image}
                  key={image.src}
                  locale={locale}
                  onOpen={setSelectedImage}
                  openImageLabel={copy.openImage}
                  showCreditBadge={showCreditBadge}
                />
              );
            })}
          </div>
        </section>
      ))}
      <ImageLightbox
        closeLabel={copy.closeImage}
        dialogLabel={copy.lightboxLabel}
        image={selectedImage}
        onClose={closeLightbox}
      />
    </div>
  );
}
