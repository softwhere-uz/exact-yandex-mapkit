// Expo's configuration for EAS Build only. Exact's own manifest is app.json; EAS reads this file instead and gets
// none of app.json (Exact's native CI preparation, docs/reference.md). The bundle id matches app.json's app.id.
module.exports = {
  name: 'YandexMapDemo',
  slug: 'yandex-map-demo',
  owner: 'kamuran',
  version: process.env.EXACT_VERSION || '0.2.0',
  ios: { bundleIdentifier: 'uz.softwhere.yandexmapdemo' },
  android: { package: 'uz.softwhere.yandexmapdemo' },
  extra: { eas: { projectId: '41b8a7dc-50b3-403c-b8ce-e16195dcd0a2' } },
};
