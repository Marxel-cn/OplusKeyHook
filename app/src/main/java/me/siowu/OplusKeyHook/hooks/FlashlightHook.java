package me.siowu.OplusKeyHook.hooks;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * SystemUI 进程里的官方手电锚点。
 *
 * shell 发送 me.siowu.OplusKeyHook.TOGGLE_FLASHLIGHT（或 SET_FLASHLIGHT + boolean extra "on"），
 * 由 SystemUI 进程内的 FlashlightControllerImpl.setFlashlightFromUser() 执行，
 * 等价于点控制中心手电磁贴 / 官方快捷键长按手电：状态同步、有流体云胶囊、不会拉高屏幕亮度。
 */
public class FlashlightHook {
    public static final String ACTION_TOGGLE = "me.siowu.OplusKeyHook.TOGGLE_FLASHLIGHT";
    public static final String ACTION_SET = "me.siowu.OplusKeyHook.SET_FLASHLIGHT";

    private static volatile Object sController;
    private static volatile boolean sRegistered;

    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) {
            return;
        }
        if (lpparam.processName != null && !"com.android.systemui".equals(lpparam.processName)) {
            return;
        }

        try {
            Class<?> implClass = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.policy.FlashlightControllerImpl", lpparam.classLoader);
            XposedBridge.hookAllConstructors(implClass, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    sController = param.thisObject;
                    XposedBridge.log("[OplusKeyHook] FlashlightControllerImpl captured");
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("[OplusKeyHook] hook FlashlightControllerImpl failed: " + t);
        }

        try {
            Class<?> appClass = XposedHelpers.findClass(
                    "com.android.systemui.SystemUIApplication", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(appClass, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    registerReceiver((Context) param.thisObject);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("[OplusKeyHook] hook SystemUIApplication failed: " + t);
        }
    }

    private static void registerReceiver(Context context) {
        if (sRegistered) {
            return;
        }
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (intent == null) {
                    return;
                }
                String action = intent.getAction();
                if (ACTION_TOGGLE.equals(action)) {
                    toggle();
                } else if (ACTION_SET.equals(action)) {
                    set(intent.getBooleanExtra("on", false));
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_TOGGLE);
        filter.addAction(ACTION_SET);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            sRegistered = true;
            XposedBridge.log("[OplusKeyHook] flashlight receiver registered");
        } catch (Throwable t) {
            XposedBridge.log("[OplusKeyHook] register flashlight receiver failed: " + t);
        }
    }

    private static void toggle() {
        Object c = sController;
        if (c == null) {
            XposedBridge.log("[OplusKeyHook] flashlight: controller is null");
            return;
        }
        try {
            boolean enabled = (Boolean) XposedHelpers.callMethod(c, "isEnabled");
            set(!enabled);
        } catch (Throwable t) {
            XposedBridge.log("[OplusKeyHook] flashlight toggle failed: " + t);
        }
    }

    private static void set(boolean on) {
        Object c = sController;
        if (c == null) {
            XposedBridge.log("[OplusKeyHook] flashlight: controller is null");
            return;
        }
        try {
            XposedHelpers.callMethod(c, "setFlashlightFromUser", on);
            XposedBridge.log("[OplusKeyHook] flashlight -> " + on);
        } catch (Throwable t) {
            XposedBridge.log("[OplusKeyHook] flashlight set failed: " + t);
        }
    }
}
