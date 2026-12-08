// 官方方形素材只用于主机菜单和订单卡带；独立详情页继续使用目录中的横幅。
const covers = import.meta.glob<string>('../assets/square-covers/*.jpg', {
  eager: true,
  query: '?url',
  import: 'default',
})

export function squareCover(coverUrl: string) {
  const filename = coverUrl.split(/[?#]/)[0]?.split('/').pop()
  // 管理员新上传的封面仍使用原资源，不按游戏名称覆盖上传结果。
  return covers[`../assets/square-covers/${filename}`] ?? coverUrl
}
