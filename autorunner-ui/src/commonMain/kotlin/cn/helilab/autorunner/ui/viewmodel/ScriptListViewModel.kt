package cn.helilab.autorunner.ui.viewmodel

import cn.helilab.autorunner.core.di.AppContainer
import cn.helilab.autorunner.core.model.ScriptModel
import cn.helilab.autorunner.core.script.ImportResult
import cn.helilab.autorunner.core.script.ScriptRecord
import cn.helilab.autorunner.ui.platform.ScriptTransferController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 脚本库页面的状态持有者。
 *
 * 负责加载、搜索、重命名 / 复制 / 删除，以及经由平台 [ScriptTransferController]
 * 完成导入 / 导出的往返流程。
 */
class ScriptListViewModel(
    private val container: AppContainer,
    private val transfer: ScriptTransferController? = null,
) {

    private val repository = container.scriptRepository
    private val scope = container.scope

    /** 全部已存储的脚本，最新的排在前面。 */
    val scripts: StateFlow<List<ScriptRecord>> = repository.scripts

    /**
     * 开启了「调试」开关的脚本 id 集合（见 [AppSettings.debugScriptIds]）。
     * 卡片上的开关状态由它驱动。
     */
    val debugScriptIds: StateFlow<Set<String>> = container.settingsRepository.settings
        .map { it.debugScriptIds }
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = container.settingsRepository.current.debugScriptIds,
        )

    private val _query = MutableStateFlow("")

    val query: StateFlow<String> = _query.asStateFlow()

    private val _selectedId = MutableStateFlow<String?>(null)

    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)

    /** 一次性用户反馈，用 MIUIX 对话框展示。 */
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)

    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _visibleScripts = MutableStateFlow<List<ScriptRecord>>(emptyList())

    /**
     * 匹配 [query] 的脚本（不区分大小写，匹配名称 / 描述 / 标签）。
     *
     * 查询变化或仓库发出新数据时都会重新计算，而不是用 `stateIn` 派生，
     * 以保证列表不会落后一帧。
     */
    val visibleScripts: StateFlow<List<ScriptRecord>> = _visibleScripts.asStateFlow()

    init {
        scope.launch { repository.scripts.collect { applyFilter() } }
        refresh()
        transfer?.let { controller ->
            controller.onPicked = { fileName, content -> importText(content, fileName) }
        }
    }

    fun refresh() {
        scope.launch { repository.refresh() }
    }

    fun setQuery(value: String) {
        _query.value = value
        applyFilter()
    }

    private fun applyFilter() {
        val list = scripts.value
        val needle = _query.value.trim().lowercase()
        _visibleScripts.value = if (needle.isEmpty()) {
            list
        } else {
            list.filter { record ->
                record.name.lowercase().contains(needle) ||
                    record.description.lowercase().contains(needle) ||
                    record.script.info.tags.any { tag -> tag.lowercase().contains(needle) }
            }
        }
    }

    fun select(id: String?) {
        _selectedId.value = id
    }

    /** 开 / 关指定脚本卡片上的「调试」开关。 */
    fun setScriptDebug(id: String, enabled: Boolean) {
        container.settingsRepository.setScriptDebugEnabled(id, enabled)
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun delete(id: String) {
        scope.launch {
            val record = repository.load(id)
            if (repository.delete(id)) {
                if (_selectedId.value == id) _selectedId.value = null
                _message.value = "已删除「${record?.name ?: id}」"
            } else {
                _message.value = "删除失败"
            }
        }
    }

    fun duplicate(id: String) {
        scope.launch {
            val copy = repository.duplicate(id)
            _message.value = if (copy != null) "已创建副本「${copy.name}」" else "复制失败"
        }
    }

    fun rename(id: String, newName: String) {
        scope.launch {
            val renamed = repository.rename(id, newName)
            _message.value = if (renamed != null) "已重命名为「${renamed.name}」" else "重命名失败"
        }
    }

    fun deleteAll() {
        scope.launch {
            val count = repository.deleteAll()
            _selectedId.value = null
            _message.value = "已清空 $count 个脚本"
        }
    }

    /** 导入一段 `.arscript` 内容（来自 SAF、剪贴板或分享 Intent）。 */
    fun importText(content: String, fileName: String? = null) {
        scope.launch {
            // 兼容浏览器/系统重复下载时附加的「 (1)」，如「测试.arscript (1)」。
            val normalizedName = fileName?.trim()?.replace(DUPLICATE_SUFFIX, "")
            if (fileName != null &&
                normalizedName?.endsWith(SCRIPT_SUFFIX, ignoreCase = true) != true &&
                normalizedName?.endsWith(".json", ignoreCase = true) != true
            ) {
                _message.value = "请选择 .arscript 文件（当前选择的是「$fileName」）"
                return@launch
            }
            _busy.value = true
            when (val result = repository.importFromText(content, fileName)) {
                is ImportResult.Success -> {
                    _selectedId.value = result.record.id
                    _message.value = buildString {
                        append("已导入「${result.record.name}」")
                        if (result.warnings.isNotEmpty()) {
                            append("（")
                            append(result.warnings.first())
                            append("）")
                        }
                    }
                }

                is ImportResult.Failure -> _message.value = "导入失败：${result.message}"
            }
            _busy.value = false
        }
    }

    fun importFromClipboard() {
        _message.value = "请使用「导入」选择 .arscript 文件，或粘贴脚本文本"
    }

    /** 把 [id] 对应的脚本序列化后交给平台导出流程。 */
    fun export(id: String) {
        scope.launch {
            val record = repository.load(id) ?: run {
                _message.value = "脚本不存在"
                return@launch
            }
            if (record.stepCount == 0) {
                _message.value = "「${record.name}」不包含任何动作"
                return@launch
            }
            val content = repository.exportToText(id) ?: run {
                _message.value = "导出失败"
                return@launch
            }
            val fileName = repository.suggestedFileName(id)
            val controller = transfer
            if (controller == null) {
                _message.value = "当前平台不支持文件导出"
            } else {
                controller.exportScript(fileName, content)
                _message.value = "已生成 ${fileName}，请在系统文件选择器中选择保存位置"
            }
        }
    }

    /** 分享序列化后的脚本（系统分享面板），并回退到剪贴板。 */
    fun share(id: String) {
        scope.launch {
            val content = repository.exportToText(id) ?: run {
                _message.value = "导出失败"
                return@launch
            }
            val fileName = repository.suggestedFileName(id)
            val controller = transfer
            if (controller == null) {
                _message.value = "当前平台不支持分享"
                return@launch
            }
            controller.shareScript(fileName, content)
        }
    }

    fun copyToClipboard(id: String) {
        scope.launch {
            val content = repository.exportToText(id) ?: return@launch
            transfer?.copyToClipboard(repository.suggestedFileName(id), content)
            _message.value = "脚本 JSON 已复制到剪贴板"
        }
    }

    fun launchImportPicker() {
        transfer?.pickScriptFile() ?: run { _message.value = "当前平台不支持文件导入" }
    }

    private companion object {
        const val SCRIPT_SUFFIX = ".arscript"

        /** 重复下载时系统附加的「 (1)」「(2)」等尾部编号。 */
        val DUPLICATE_SUFFIX = Regex("""\s*\(\d+\)\s*$""")
    }

    /** 保存录制页面产出的脚本。 */
    fun save(script: ScriptModel, onSaved: ((ScriptRecord) -> Unit)? = null) {
        scope.launch {
            val record = repository.save(null, script)
            _message.value = "已保存「${record.name}」"
            onSaved?.invoke(record)
        }
    }
}
