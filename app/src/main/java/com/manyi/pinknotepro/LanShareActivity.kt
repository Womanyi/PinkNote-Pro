package com.manyi.pinknotepro

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.manyi.pinknotepro.net.LanShareManager
import com.manyi.pinknotepro.net.LanShareServer
import com.manyi.pinknotepro.ui.Palette
import com.manyi.pinknotepro.ui.PinkBaseActivity
import com.manyi.pinknotepro.ui.UiKit
import com.manyi.pinknotepro.ui.cardUi
import com.manyi.pinknotepro.ui.design.WeilianDialogs
import com.manyi.pinknotepro.ui.design.dp
import com.manyi.pinknotepro.ui.design.iconButton
import com.manyi.pinknotepro.ui.design.outlineButton
import com.manyi.pinknotepro.ui.design.primaryButton
import com.manyi.pinknotepro.ui.design.roundedBg
import com.manyi.pinknotepro.ui.design.textButton
import com.manyi.pinknotepro.ui.labelUi
import com.manyi.pinknotepro.util.FileOpener

class LanShareActivity : PinkBaseActivity() {

    private lateinit var statusDot: View
    private lateinit var statusLabel: TextView
    private lateinit var addressLabel: TextView
    private lateinit var portLabel: TextView
    private lateinit var mainBtnHost: LinearLayout
    private lateinit var copyBtnHost: LinearLayout
    private var pendingStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun buildUi() {
        val p = palette()
        val root = FrameLayout(this).apply { setBackgroundColor(p.background) }
        setContentView(root)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(8), dp(2))
        }
        val back = iconButton(R.drawable.ic_back, R.color.weilian_on_surface_variant, background = false)
        back.setOnClickListener { finish(); slideOut() }
        topBar.addView(back)
        topBar.addView(labelUi("局域网分享", 18f, p.onSurface, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(topBar)

        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(36))
        }
        scroll.addView(body)
        column.addView(scroll)

        // 状态卡
        val card = cardUi(p, 20f)
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)) }
        card.addView(inner)
        val stateRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusDot = View(this).apply {
            background = roundedBg(p.iconMuted, 5f)
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) }
        }
        stateRow.addView(statusDot)
        statusLabel = labelUi("未开启", 16f, p.onSurface, true)
        stateRow.addView(statusLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        inner.addView(stateRow)

        inner.addView(labelUi("访问地址", 11.5f, p.onSurfaceVariant, true).apply { setPadding(0, dp(14), 0, dp(4)) })
        addressLabel = labelUi("", 15f, p.onSurface, true).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        inner.addView(addressLabel)
        inner.addView(labelUi("用同一 Wi-Fi 下的电脑或手机浏览器打开上面的地址", 11.5f, p.onSurfaceVariant).apply { setPadding(0, dp(4), 0, 0) })

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0) }
        copyBtnHost = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(copyBtnHost, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        val portWrap = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        portWrap.addView(labelUi("端口", 13f, p.onSurfaceVariant, true).apply { setPadding(0, 0, dp(6), 0) })
        portLabel = labelUi("8765", 14f, p.onSurface, true).apply { typeface = Typeface.MONOSPACE }
        portWrap.addView(portLabel)
        val editPort = textButton("修改", R.color.weilian_primary)
        editPort.setOnClickListener { changePort() }
        portWrap.addView(editPort)
        btnRow.addView(portWrap)
        inner.addView(btnRow)

        mainBtnHost = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0) }
        inner.addView(mainBtnHost)
        body.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // 说明卡
        val tips = cardUi(p, 20f)
        val tipsInner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)) }
        tips.addView(tipsInner)
        tipsInner.addView(labelUi("分享说明", 14f, p.onSurface, true))
        val lines = listOf(
            "只读分享：不提供编辑与删除，回收站里的笔记不会出现在网页上。",
            "网页与 App 共用同一套渲染：Markdown 标题、表格、KaTeX 公式、代码高亮、图片与附件下载。",
            "附件与图片通过本机 HTTP 提供，点击即可下载；备份会打包为 .pinknote 下载。",
            "离开此页面分享仍会继续，直到点「停止分享」或应用退出。",
            "只在本机局域网内可见，不经过互联网；分享期间请确保处于可信 Wi-Fi。",
        )
        for (line in lines) {
            tipsInner.addView(labelUi("• $line", 12.5f, p.onSurfaceVariant).apply {
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(0, dp(8), 0, 0)
            })
        }
        body.addView(tips, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun render() {
        val p = palette()
        val running = LanShareManager.isRunning()
        val port = if (running) LanShareManager.port() else settings().lanPort
        val ip = LanShareManager.localIpv4()
        val url = if (ip != null) "http://$ip:$port" else "未连接到局域网 Wi-Fi"
        statusLabel.text = if (running) "正在分享" else "未开启"
        statusDot.background = roundedBg(if (running) p.success else p.iconMuted, 5f)
        addressLabel.text = url
        addressLabel.setTextColor(if (running && ip != null) p.onSurface else p.onSurfaceVariant)
        portLabel.text = port.toString()

        copyBtnHost.removeAllViews()
        val copy = outlineButton("复制地址")
        copy.alpha = if (running && ip != null) 1f else 0.45f
        copy.setOnClickListener {
            if (ip == null) {
                toast("未连接到局域网 Wi-Fi")
            } else {
                FileOpener.copyText(this, "访问地址", url)
            }
        }
        copyBtnHost.addView(copy, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        mainBtnHost.removeAllViews()
        if (running) {
            val stop = outlineButton("停止分享")
            stop.setOnClickListener { stopShare() }
            mainBtnHost.addView(stop, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            val start = primaryButton("开启分享")
            start.setOnClickListener { startShare() }
            mainBtnHost.addView(start, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun startShare() {
        if (LanShareManager.isRunning()) return
        if (LanShareManager.localIpv4() == null) {
            toast("未连接到局域网 Wi-Fi，请先连接 Wi-Fi")
            return
        }
        if (pendingStart) return
        pendingStart = true
        val port = settings().lanPort
        LanShareManager.start(this, port, object : LanShareServer.Listener {
            override fun onRunning(port: Int) {
                runOnUiThread {
                    pendingStart = false
                    repo().updateSettings { it.copy(lanEnabled = true) }
                    toast("分享已开启")
                    render()
                }
            }

            override fun onError(message: String) {
                runOnUiThread {
                    pendingStart = false
                    LanShareManager.stop()
                    toast("启动失败：$message（端口可能被占用）")
                    render()
                }
            }

            override fun onStopped() {
                runOnUiThread {
                    pendingStart = false
                    repo().updateSettings { it.copy(lanEnabled = false) }
                    if (!isFinishing) render()
                }
            }
        })
    }

    private fun stopShare() {
        LanShareManager.stop()
        repo().updateSettings { it.copy(lanEnabled = false) }
        toast("已停止分享")
        render()
    }

    private fun changePort() {
        if (LanShareManager.isRunning()) {
            toast("请先停止分享再修改端口")
            return
        }
        WeilianDialogs.prompt(this, "修改端口", "1024–65535", settings().lanPort.toString()) { input ->
            val v = input.trim().toIntOrNull()
            if (v == null || v !in 1024..65535) {
                toast("端口需为 1024–65535 之间的数字")
            } else {
                repo().updateSettings { it.copy(lanPort = v) }
                toast("端口已保存为 $v")
                render()
            }
        }
    }
}
