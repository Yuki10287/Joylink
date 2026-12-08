// 网页只引用缩小的 WebP；官方 JPG 原图保留在素材目录，不进入构建产物。
const covers = import.meta.glob<string>('../assets/square-covers/web/*.webp', {
  eager: true,
  query: '?url',
  import: 'default',
})

export function squareCover(coverUrl: string) {
  const filename = coverUrl.split(/[?#]/)[0]?.split('/').pop()?.replace(/\.jpg$/, '.webp')
  // 管理员新上传的封面仍使用原资源，不按游戏名称覆盖上传结果。
  return covers[`../assets/square-covers/web/${filename}`] ?? coverUrl
}
