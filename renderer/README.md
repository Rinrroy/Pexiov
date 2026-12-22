# Pexiov Smooth 的 Android 渲染模块

此目录取自 [SoftGlass 0.1.11](https://github.com/HaoZai000/SoftGlass/tree/8438fbc9a4186989013175d4903f064d87263d60)，保留上游 commonMain 与 androidMain，遵循随附的 Apache-2.0 许可证。宿主通过 Gradle composite build 将直接和间接依赖统一到这里。

此版修改了 Android 构建配置及以下实现。搜索“Smooth 适配”可定位改动。

- DrawBackdrop.kt、GlassEffectScope.kt 通过 CompositionLocal 读取宿主窗口的运动状态，仅缩小受支持背景的中间纹理，绘制控件和内容的图层尺寸保持不变。停止运动、外扩融合和未适配效果走全分辨率。
- Smooth 3 在详情整页平移时比较控件相对同页面背景的位置，保持相对位置的控件不再因窗口坐标变化重算采样。受支持的玻璃文字按钮和图标按钮共用可缩放着色器，静止时传入 1 倍比例。
- LayerBackdrop.kt 使用节点原尺寸进行逆变换，避免纹理向上取整引起偏移。
- RuntimeShaderEffect.kt、SoftGlassLiveShader.kt 保持折射、光照、外扩和模糊的逻辑尺寸，仅在采样层与逻辑坐标间换算。顶栏沿用 NexioUI 既有渐进模糊与降噪。

升级 NexioUI 时需复核 RuntimeShaderEffect.kt 中的效果键和两遍渐进模糊的 downsampleScale 支持。未识别的键自动回退。
