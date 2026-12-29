package erl.bilico.feature.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import erl.bilico.data.network.AppCredentialAuthException
import erl.bilico.data.network.AppCredentialCaptchaChallenge
import erl.bilico.data.network.AppCredentialChallengeRequiredException
import erl.bilico.data.network.AppCredentialLoginChallenge
import erl.bilico.data.network.AppCredentialPendingSms
import erl.bilico.data.network.appCredentialGeeTestDataUrl
import erl.bilico.data.network.parseAppCredentialCaptchaResult
import erl.bilico.di.AppContainer
import erl.bilico.platform.LocalPlatformContext
import erl.bilico.platform.RichBiliWebView
import erl.bilico.platform.copyToClipboard
import erl.bilico.platform.rememberBiliWebViewController
import erl.bilico.platform.showToast
import erl.bilico.ui.NavState
import erl.bilico.ui.components.SecondaryPage
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun AppCredentialLoginScreen(
    container: AppContainer,
    nav: NavState,
    standalone: Boolean = false,
) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val hasCredential = !standalone && container.appCredentials.hasCredentialForCurrentAccount()
    var editingCredential by remember(account?.mid, hasCredential) { mutableStateOf(!hasCredential) }
    val scope = rememberCoroutineScope()
    val captchaController = rememberBiliWebViewController()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var loadingCaptcha by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var loginChallenge by remember { mutableStateOf<AppCredentialLoginChallenge?>(null) }
    var challengeAccountMid by remember { mutableStateOf<Long?>(null) }
    var captchaChallenge by remember { mutableStateOf<AppCredentialCaptchaChallenge?>(null) }
    var pendingSms by remember { mutableStateOf<AppCredentialPendingSms?>(null) }
    var captchaRequestVersion by remember { mutableStateOf(0L) }
    var captchaRequestJob by remember { mutableStateOf<Job?>(null) }
    val platformContext = LocalPlatformContext.current

    SideEffect {
        captchaController.setAppCredentialCaptchaDiagnosticsEnabled(
            loginChallenge != null && captchaChallenge != null && pendingSms == null,
        )
    }

    fun invalidateCaptchaRequest() {
        captchaRequestVersion += 1L
        captchaRequestJob?.cancel()
        captchaRequestJob = null
        loadingCaptcha = false
    }

    fun requestCaptcha(expectedMid: Long?) {
        captchaRequestJob?.cancel()
        captchaRequestVersion += 1L
        val requestVersion = captchaRequestVersion
        loadingCaptcha = true
        captchaChallenge = null
        pendingSms = null
        smsCode = ""
        message = "正在准备短信安全验证…"
        captchaRequestJob = scope.launch {
            try {
                val challenge = if (standalone) {
                    container.appCredentials.prepareSmsCaptchaForAppLogin()
                } else {
                    val mid = expectedMid ?: error("当前 BiliCO 账号已变化，请重新开始绑定")
                    container.appCredentials.prepareSmsCaptcha(mid)
                }
                if (requestVersion == captchaRequestVersion) {
                    captchaChallenge = challenge
                    message = "请完成下方滑动验证以发送短信"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (requestVersion == captchaRequestVersion) {
                    message = error.message ?: "无法准备图形验证；本次未保存凭证，请稍后重试"
                }
            } finally {
                if (requestVersion == captchaRequestVersion) {
                    loadingCaptcha = false
                    captchaRequestJob = null
                }
            }
        }
    }

    SecondaryPage(title = if (standalone) "App 账号登录" else "绑定 App 凭证", onBack = nav::pop) {
        item(key = "app-credential-login") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = if (standalone) "登录 App 账号，用于网页授权" else "为当前 BiliCO 账号绑定",
                        style = COUITheme.textStyles.title3,
                    )
                    if (!standalone) {
                        Text(
                            text = account?.let { "${it.name}（UID ${it.mid}）" } ?: "请先登录 BiliCO",
                            style = COUITheme.textStyles.body1,
                            color = COUITheme.colorScheme.onSurface,
                        )
                    }

                    if (loginChallenge == null && hasCredential && !editingCredential) {
                        Text(
                            text = "当前账号已绑定独立 App 凭证",
                            style = COUITheme.textStyles.title3,
                        )
                        Text(
                            text = "后续网页登录码授权会自动复用此凭证，无需每次重新登录或绑定。密码不会保存；凭证仅与当前 BiliCO UID 关联。",
                            style = COUITheme.textStyles.body1,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                        Button(
                            enabled = !submitting,
                            onClick = {
                                editingCredential = true
                                message = null
                            },
                        ) {
                            Text("更新独立凭证")
                        }
                    } else if (loginChallenge == null) {
                        if (hasCredential) {
                            Text(
                                text = "更新现有独立凭证；如果更新失败，原凭证仍会保留。",
                                style = COUITheme.textStyles.footnote2,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                        }
                        TextField(
                            value = username,
                            onValueChange = { username = it; message = null },
                            modifier = Modifier.fillMaxWidth(),
                            label = "B 站手机号 / 邮箱 / 用户名",
                            backgroundMode = TextFieldMode.Line,
                            singleLine = true,
                            showClearButton = true,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "密码",
                                style = COUITheme.textStyles.footnote1,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                            ) {
                                if (password.isEmpty()) {
                                    Text(
                                        text = "仅用于本次加密登录",
                                        style = COUITheme.textStyles.body1,
                                        color = COUITheme.colorScheme.onSurfaceSecondary,
                                    )
                                }
                                BasicTextField(
                                    value = password,
                                    onValueChange = { password = it; message = null },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    textStyle = COUITheme.textStyles.body1.copy(color = COUITheme.colorScheme.onSurface),
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                )
                            }
                        }
                        Text(
                            text = if (standalone) {
                                "登录成功后会按 UID 自动保存 App access token / CSRF，供网页登录二维码授权使用。它与 BiliCO 的 Cookie 登录态分开保存，不会替换或清除 SESSDATA；密码只用于本次请求，不会保存。"
                            } else {
                                "此凭证独立保存并绑定到上方当前账号；不会替换 BiliCO 的 Cookie 登录态，也不会使用 TV token。密码只用于本次请求，不会保存。"
                            },
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                        Button(
                            enabled = !submitting && (standalone || (account != null && container.session.isLoggedIn())),
                            onClick = {
                                val loginName = username.trim()
                                val submittedPassword = password
                                if (loginName.isEmpty() || submittedPassword.isEmpty()) {
                                    message = "请输入账号和密码"
                                    return@Button
                                }
                                val expectedMid = if (standalone) null else account?.mid ?: return@Button
                                password = ""
                                submitting = true
                                message = "正在安全登录并核对账号…"
                                scope.launch {
                                    try {
                                        val credential = if (standalone) {
                                            container.appCredentials.loginAppAccount(loginName, submittedPassword)
                                        } else {
                                            container.appCredentials.loginForCurrentAccount(loginName, submittedPassword)
                                        }
                                        if (standalone) {
                                            message = "App 账号登录成功，网页授权凭证已按 UID 自动保存。BiliCO Cookie 登录态未更改。"
                                            showToast(platformContext, "App 授权凭证已保存；BiliCO 登录状态未更改")
                                            nav.pop()
                                        } else if (credential.accountMid != expectedMid) {
                                            message = "登录返回账号与当前 BiliCO 账号不匹配，凭证未绑定"
                                        } else {
                                            message = if (hasCredential) "独立 App 凭证已更新" else "独立 App 凭证已绑定"
                                            nav.pop()
                                        }
                                    } catch (challengeError: AppCredentialChallengeRequiredException) {
                                        loginChallenge = challengeError.challenge
                                        challengeAccountMid = expectedMid
                                        message = "此登录需要验证手机号，凭证尚未保存"
                                        requestCaptcha(expectedMid)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (error: AppCredentialAuthException) {
                                        message = error.message ?: "App 登录失败，请重试"
                                    } catch (_: IllegalArgumentException) {
                                        message = "账号或密码格式无效，请检查后重试"
                                    } catch (_: Exception) {
                                        message = "登录未完成，请检查网络或当前账号状态后重试"
                                    } finally {
                                        submitting = false
                                    }
                                }
                            },
                        ) {
                            Text(
                                if (submitting) "处理中…" else if (standalone) "登录并保存 App 凭证"
                                else if (hasCredential) "更新并保存" else "绑定独立凭证",
                            )
                        }
                    } else {
                        val challenge = loginChallenge!!
                        val expectedMid = challengeAccountMid
                        Text(
                            text = if (challenge.status == 2) "登录风险验证" else "新设备验证",
                            style = COUITheme.textStyles.title3,
                        )
                        Text(
                            text = "验证码将发送至 ${challenge.maskedPhone}。验证完成前不会保存凭证；此流程不会更改 BiliCO Cookie 登录态。",
                            style = COUITheme.textStyles.body1,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                        val captcha = captchaChallenge
                        if (pendingSms == null && captcha != null) {
                            RichBiliWebView(
                                url = appCredentialGeeTestDataUrl(captcha),
                                controller = captchaController,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                                onCustomScheme = { rawUrl ->
                                    val proof = parseAppCredentialCaptchaResult(rawUrl, captcha)
                                    if (proof == null) {
                                        message = "图形验证结果无效；请重新获取验证"
                                    } else if (!standalone && expectedMid == null) {
                                        message = "当前账号已变化，请重新开始绑定"
                                    } else if (!submitting) {
                                        submitting = true
                                        loadingCaptcha = true
                                        message = "验证通过，正在发送短信…"
                                        scope.launch {
                                            try {
                                                pendingSms = if (standalone) {
                                                    container.appCredentials.sendSmsCodeForAppLogin(challenge, captcha, proof)
                                                } else {
                                                    val mid = expectedMid ?: error("当前 BiliCO 账号已变化，请重新开始绑定")
                                                    container.appCredentials.sendSmsCode(mid, challenge, captcha, proof)
                                                }
                                                captchaChallenge = null
                                                message = "短信已发送至 ${challenge.maskedPhone}"
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (error: Exception) {
                                                captchaChallenge = null
                                                message = error.message ?: "短信发送失败；请重新获取图形验证"
                                            } finally {
                                                submitting = false
                                                loadingCaptcha = false
                                            }
                                        }
                                    }
                                    true
                                },
                            )
                            TextButton(
                                text = "重新加载验证",
                                enabled = !loadingCaptcha && !submitting && (standalone || expectedMid != null),
                                onClick = { if (standalone) requestCaptcha(null) else expectedMid?.let(::requestCaptcha) },
                            )
                            TextButton(
                                text = "复制验证日志",
                                onClick = {
                                    val logs = captchaController.appCredentialCaptchaDiagnosticLogs
                                    val text = logs.joinToString("\n").ifBlank { "尚无图形验证诊断日志。" }
                                    copyToClipboard(platformContext, text, "BiliCO 图形验证诊断日志")
                                    showToast(platformContext, "已复制图形验证诊断日志")
                                },
                            )
                        } else if (pendingSms == null) {
                            Text(
                                text = if (loadingCaptcha) "正在加载验证…" else "无法加载图形验证",
                                style = COUITheme.textStyles.body1,
                                color = COUITheme.colorScheme.onSurfaceSecondary,
                            )
                            TextButton(
                                text = "重新获取验证",
                                enabled = !loadingCaptcha && !submitting && (standalone || expectedMid != null),
                                onClick = { if (standalone) requestCaptcha(null) else expectedMid?.let(::requestCaptcha) },
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "短信验证码",
                                    style = COUITheme.textStyles.footnote1,
                                    color = COUITheme.colorScheme.onSurfaceSecondary,
                                )
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                    if (smsCode.isEmpty()) {
                                        Text(
                                            text = "输入收到的验证码",
                                            style = COUITheme.textStyles.body1,
                                            color = COUITheme.colorScheme.onSurfaceSecondary,
                                        )
                                    }
                                    BasicTextField(
                                        value = smsCode,
                                        onValueChange = { value -> smsCode = value.filter(Char::isDigit).take(12) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true,
                                        textStyle = COUITheme.textStyles.body1.copy(color = COUITheme.colorScheme.onSurface),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    )
                                }
                            }
                            Button(
                                enabled = !submitting && smsCode.length in 4..12 && (standalone || expectedMid != null),
                                onClick = {
                                    val pending = pendingSms ?: return@Button
                                    submitting = true
                                    message = "正在核验短信验证码…"
                                    scope.launch {
                                        try {
                                            val credential = if (standalone) {
                                                container.appCredentials.verifySmsCodeForAppLogin(pending, smsCode)
                                            } else {
                                                val mid = expectedMid ?: error("当前 BiliCO 账号已变化；凭证未保存")
                                                container.appCredentials.verifySmsCode(mid, pending, smsCode)
                                            }
                                            if (!standalone && credential.accountMid != expectedMid) {
                                                message = "验证返回账号与当前 BiliCO 账号不匹配；凭证未保存"
                                            } else if (standalone) {
                                                message = "App 账号登录成功，网页授权凭证已按 UID 自动保存。BiliCO Cookie 登录态未更改。"
                                                showToast(platformContext, "App 授权凭证已保存；BiliCO 登录状态未更改")
                                                nav.pop()
                                            } else {
                                                message = if (hasCredential) "独立 App 凭证已更新" else "独立 App 凭证已绑定"
                                                nav.pop()
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: AppCredentialAuthException) {
                                            message = error.message ?: "短信验证失败，请重试"
                                        } catch (_: IllegalArgumentException) {
                                            message = "短信验证码格式无效或账号不匹配；凭证未保存"
                                        } catch (_: Exception) {
                                            message = "短信验证未完成；凭证未保存，请检查后重试"
                                        } finally {
                                            submitting = false
                                        }
                                    }
                                },
                            ) {
                                Text(if (submitting) "处理中…" else if (standalone) "验证并保存 App 凭证" else "验证并绑定")
                            }
                            TextButton(
                                text = "重新获取短信",
                                enabled = !submitting && (standalone || expectedMid != null),
                                onClick = { if (standalone) requestCaptcha(null) else expectedMid?.let(::requestCaptcha) },
                            )
                        }
                        TextButton(
                            text = "取消手机号验证",
                            enabled = !submitting,
                            onClick = {
                                invalidateCaptchaRequest()
                                loginChallenge = null
                                challengeAccountMid = null
                                captchaChallenge = null
                                pendingSms = null
                                smsCode = ""
                                message = "手机号验证已取消；没有保存凭证"
                            },
                        )
                    }

                    message?.let {
                        Text(text = it, style = COUITheme.textStyles.footnote2, color = COUITheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
