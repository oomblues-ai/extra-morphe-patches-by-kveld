package com.kveld9.morphe.extra.extension;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.MessageDigest;
import java.util.Map;

public class CapcutSignatureSpoof {
    private static volatile boolean initialized = false;
    private static final String DEFAULT_PACKAGE_NAME = "com.lemon.lvoverseas";
    private static volatile String pkg = DEFAULT_PACKAGE_NAME;
    private static final String EXPECTED_SHA1 = "52cd573ef0aaff4c188a726d37401a73df7eb06d";
    private static final String ORIGINAL_CERT_HEX = "308202e7308201cfa00302010202041ae72b8c300d06092a864886f70d01010b0500302431123010060355040a13096279746564616e6365310e300c060355040313056c656d6f6e301e170d3139303530373132333532385a170d3434303433303132333532385a302431123010060355040a13096279746564616e6365310e300c060355040313056c656d6f6e30820122300d06092a864886f70d01010105000382010f003082010a02820101009088277d275f648724cc4c0576914950d5fcea42a209ffd1cb27a0d9dbae33844f1b3c78992b6ba2adcaf61012b3b8443e968a5eea6497c803321fea8644eb32477994544a8297d3749a04dcdff6e60aef19d171d9e139abde56b096d9e16d0313eed06937d3a7ef324835c820edd78d597c59025eb541abb7353c5c2606e39f6fd9c9c439cd828ab1180dbf1b3f899d52927b236a3f6e4186b82bd925dd1417f65d4efc27445f7e144b31144413c77a44581a711ed87cb8b168327f5072b1a18576a9ccb3cf378b6ad7ac88edbdc695bbddd9ee8f6a09da26d669dd30a4ce46310118adeb179ca548dd82aac64314e3b8040208782b89e3f3a29a28af07d7d30203010001a321301f301d0603551d0e04160414e5dcf0b9d001aeb34fe7af793579a30d1ff665e4300d06092a864886f70d01010b05000382010100525b70a69ea0c026969fa998f816755ad7ac84d6c103b9514828b032176b349db02bbfd5b82260f80f24a2e74f717771f72afcfad0e1d6966682a9bd308efd5fa532c358dfb51818d36a2feccbeb57d04be2156b055aceb43e574db73fd5c663c57c309220508441184bae208f0f5303f818853b6d7b778bc10df7091103e92d92bbffc8d3c6e4dcceae5e2ded43452d06672f52c0bf53f7deeb7edacb9087b48cb2d0c14a612107bc7572665f0233639a8d4dbda12f3aeaff3d13500bddd3dbf4655bc08e0a22c165a3671af48bb0bacbdb54fdd0e07f60b605f19e4c8c97c995e5726fab6febd201a763ba80c7413fbfd3898a79fd8645180bd28103d96ed1";

    public static synchronized void init(Context context) {
        if (initialized) return;
        initialized = true;
        try {
            if (context != null) {
                String contextPkg = context.getPackageName();
                if (contextPkg != null && !contextPkg.isEmpty()) {
                    pkg = contextPkg;
                }
            }
            bypassHiddenApi();
            Object proxy = installPackageManagerProxy();
            installServiceManagerHook(proxy);
            clearPglVerdictCache(context);
            verifySpoof(context);
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("[CapCut Signature Report] Spoof inactive: " + (msg != null ? msg : t.getClass().getSimpleName()) + ".");
        }
    }

    public static void init(Application app) {
        init((Context) app);
    }

    private static void bypassHiddenApi() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L");
            }
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("[CapCut Signature Report] Setup note: HiddenApiBypass failed: " + (msg != null ? msg : t.getClass().getSimpleName()));
        }
    }

    private static Object installPackageManagerProxy() {
        try {
            Class<?> activityThreadClass = Class.forName("android.app.ActivityThread");
            Field sPackageManagerField = activityThreadClass.getDeclaredField("sPackageManager");
            sPackageManagerField.setAccessible(true);

            Object original = getOriginalPackageManager(activityThreadClass, sPackageManagerField);
            if (original == null) {
                System.out.println("[CapCut Signature Report] Setup note: sPackageManager hook failed: original package manager is null");
                return null;
            }

            Object proxy = createPackageManagerProxy(original);
            sPackageManagerField.set(null, proxy);
            return proxy;
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("[CapCut Signature Report] Setup note: sPackageManager hook failed: " + (msg != null ? msg : t.getClass().getSimpleName()));
            return null;
        }
    }

    private static Object getOriginalPackageManager(Class<?> activityThreadClass, Field sPackageManagerField) throws Exception {
        Object current = sPackageManagerField.get(null);
        if (current == null) {
            Method getMethod = activityThreadClass.getDeclaredMethod("getPackageManager");
            getMethod.setAccessible(true);
            getMethod.invoke(null);
            current = sPackageManagerField.get(null);
        }
        return current;
    }

    private static Object createPackageManagerProxy(final Object original) throws Exception {
        Class<?> iPackageManagerClass = Class.forName("android.content.pm.IPackageManager");
        return Proxy.newProxyInstance(
            iPackageManagerClass.getClassLoader(),
            new Class<?>[] { iPackageManagerClass },
            new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                    if (isPackageInfoCall(method, args)) {
                        PackageInfo info = (PackageInfo) method.invoke(original, args);
                        if (info != null) spoofSignature(info);
                        return info;
                    }
                    return invokeTarget(original, method, args);
                }
            }
        );
    }

    private static boolean isPackageInfoCall(Method method, Object[] args) {
        if (pkg == null || args == null || args.length == 0 || args[0] == null) return false;
        if (!PackageInfo.class.isAssignableFrom(method.getReturnType())) return false;
        if (!method.getName().contains("PackageInfo")) return false;
        String requestedPkg = extractPackageName(args[0]);
        return pkg.equals(requestedPkg);
    }

    private static String extractPackageName(Object obj) {
        if (obj instanceof String) {
            return (String) obj;
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            if (obj instanceof android.content.pm.VersionedPackage) {
                return ((android.content.pm.VersionedPackage) obj).getPackageName();
            }
        }
        try {
            Method m = obj.getClass().getMethod("getPackageName");
            Object res = m.invoke(obj);
            if (res instanceof String) return (String) res;
        } catch (Throwable ignored) {}
        return null;
    }

    private static Object invokeTarget(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getTargetException();
        }
    }

    private static void installServiceManagerHook(final Object packageManagerProxy) {
        if (packageManagerProxy == null) return;
        try {
            Class<?> serviceManagerClass = Class.forName("android.os.ServiceManager");
            Field sCacheField = serviceManagerClass.getDeclaredField("sCache");
            sCacheField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, android.os.IBinder> sCache =
                (Map<String, android.os.IBinder>) sCacheField.get(null);
            final android.os.IBinder originalBinder =
                (android.os.IBinder) serviceManagerClass.getMethod("getService", String.class).invoke(null, "package");
            if (originalBinder != null && sCache != null) {
                android.os.IBinder proxiedBinder = createServiceBinderProxy(originalBinder, packageManagerProxy);
                sCache.put("package", proxiedBinder);
            }
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("[CapCut Signature Report] Setup note: ServiceManager hook failed: " + (msg != null ? msg : t.getClass().getSimpleName()));
        }
    }

    private static android.os.IBinder createServiceBinderProxy(final android.os.IBinder originalBinder, final Object packageManagerProxy) {
        return (android.os.IBinder) Proxy.newProxyInstance(
            android.os.IBinder.class.getClassLoader(),
            new Class<?>[] { android.os.IBinder.class },
            new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                    if ("queryLocalInterface".equals(method.getName())) return packageManagerProxy;
                    return invokeTarget(originalBinder, method, args);
                }
            }
        );
    }

    private static void clearPglVerdictCache(Context context) {
        if (context == null) return;
        try {
            Class<?> v0Class = Class.forName("com.pgl.ssdk.v0");
            Method aMethod = v0Class.getDeclaredMethod("a", Context.class);
            aMethod.setAccessible(true);
            Object spObj = aMethod.invoke(null, context);
            if (spObj instanceof android.content.SharedPreferences) {
                ((android.content.SharedPreferences) spObj).edit().remove("sa").remove("se").apply();
                System.out.println("[CapCut Signature Report] Cleared cached PGL verdict keys (sa, se).");
            } else {
                System.out.println("[CapCut Signature Report] Setup note: PGL SharedPreferences instance not found.");
            }
        } catch (ClassNotFoundException e) {
            System.out.println("[CapCut Signature Report] Setup note: PGL class com.pgl.ssdk.v0 not present.");
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("[CapCut Signature Report] Setup note: clearPglVerdictCache failed: " + (msg != null ? msg : t.getClass().getSimpleName()) + ".");
        }
    }

    private static void verifySpoof(Context context) {
        if (context == null) {
            System.out.println("[CapCut Signature Report] Spoof inactive: application context is null.");
            return;
        }
        try {
            Class<?> atClass = Class.forName("android.app.ActivityThread");
            Field f = atClass.getDeclaredField("sPackageManager");
            f.setAccessible(true);
            Object pm = f.get(null);
            if (pm == null) {
                System.out.println("[CapCut Signature Report] Spoof inactive: package manager unavailable.");
            } else {
                PackageInfo info = queryOwnPackageInfo(pm);
                checkVerdict(info, installedSha1(info));
            }
        } catch (Throwable t) {
            String msg = t.getMessage();
            System.out.println("[CapCut Signature Report] Spoof inactive: " + (msg != null ? msg : t.getClass().getSimpleName()) + ".");
        }
    }

    private static PackageInfo queryOwnPackageInfo(Object pm) throws Throwable {
        int userId = myUserId();
        long flags = (long) PackageManager.GET_SIGNATURES;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            flags |= PackageManager.GET_SIGNING_CERTIFICATES;
        }
        try {
            Method m = pm.getClass().getMethod("getPackageInfo", String.class, long.class, int.class);
            return (PackageInfo) m.invoke(pm, pkg, flags, userId);
        } catch (NoSuchMethodException e) {
            Method m = pm.getClass().getMethod("getPackageInfo", String.class, int.class, int.class);
            return (PackageInfo) m.invoke(pm, pkg, (int) flags, userId);
        }
    }

    private static int myUserId() {
        try {
            Method m = Class.forName("android.os.UserHandle").getMethod("myUserId");
            return ((Integer) m.invoke(null)).intValue();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String installedSha1(PackageInfo info) {
        if (info == null) return null;
        if (info.signatures != null && info.signatures.length > 0 && info.signatures[0] != null) {
            return sha1Hex(info.signatures[0].toByteArray());
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && info.signingInfo != null) {
            try {
                Signature[] history = info.signingInfo.getSigningCertificateHistory();
                if (history != null && history.length > 0 && history[0] != null) {
                    return sha1Hex(history[0].toByteArray());
                }
                Signature[] signers = info.signingInfo.getApkContentsSigners();
                if (signers != null && signers.length > 0 && signers[0] != null) {
                    return sha1Hex(signers[0].toByteArray());
                }
            } catch (Throwable ignored) { }
        }
        return null;
    }

    private static void checkVerdict(PackageInfo info, String actualSha1) {
        if (actualSha1 == null) {
            System.out.println("[CapCut Signature Report] Spoof inactive: no signature found.");
            return;
        }
        if (EXPECTED_SHA1.equalsIgnoreCase(actualSha1)) {
            System.out.println("[CapCut Signature Report] Signature spoof active (sha1=" + EXPECTED_SHA1 + ").");
            checkSigningInfoVerdict(info);
        } else {
            System.out.println("[CapCut Signature Report] Spoof inactive: signature mismatch (sha1=" + actualSha1 + ").");
        }
    }

    private static void checkSigningInfoVerdict(PackageInfo info) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
            System.out.println("[CapCut Signature Report] Setup note: signingInfo NOT spoofed (API < 28).");
            return;
        }
        if (info == null || info.signingInfo == null) {
            System.out.println("[CapCut Signature Report] Setup note: signingInfo NOT spoofed (signingInfo is null).");
            return;
        }
        try {
            Signature sig = null;
            try {
                Signature[] history = info.signingInfo.getSigningCertificateHistory();
                if (history != null && history.length > 0 && history[0] != null) {
                    sig = history[0];
                }
            } catch (Throwable ignored) { }
            if (sig == null) {
                try {
                    Signature[] signers = info.signingInfo.getApkContentsSigners();
                    if (signers != null && signers.length > 0 && signers[0] != null) {
                        sig = signers[0];
                    }
                } catch (Throwable ignored) { }
            }
            if (sig == null) {
                System.out.println("[CapCut Signature Report] Setup note: signingInfo NOT spoofed (no certificate found).");
                return;
            }
            String actualSha1 = sha1Hex(sig.toByteArray());
            if (EXPECTED_SHA1.equalsIgnoreCase(actualSha1)) {
                System.out.println("[CapCut Signature Report] SigningInfo spoof active (sha1=" + EXPECTED_SHA1 + ").");
            } else {
                System.out.println("[CapCut Signature Report] Setup note: signingInfo NOT spoofed (signature mismatch: sha1=" + actualSha1 + ").");
            }
        } catch (Throwable t) {
            System.out.println("[CapCut Signature Report] Setup note: signingInfo NOT spoofed (" + t.getClass().getSimpleName() + ").");
        }
    }

    private static String sha1Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xf, 16));
                sb.append(Character.forDigit(b & 0xf, 16));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    @android.annotation.SuppressLint("SoonBlockedPrivateApi")
    private static void spoofSignature(PackageInfo info) {
        byte[] certBytes = hexToBytes(ORIGINAL_CERT_HEX);
        Signature sig = new Signature(certBytes);
        info.signatures = new Signature[] { sig };
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            spoofSigningInfo(info, sig);
        }
    }

    @android.annotation.SuppressLint("NewApi")
    private static void spoofSigningInfo(PackageInfo info, Signature sig) {
        try {
            Class<?> sdClass;
            try {
                sdClass = Class.forName("android.content.pm.SigningDetails");
            } catch (Throwable t) {
                System.out.println("[CapCut Signature Report] Setup note: SigningDetails class lookup failed: " + t.getClass().getSimpleName());
                return;
            }
            Object signingDetails = createSigningDetails(sdClass, sig);
            if (signingDetails != null) {
                SigningInfo si = createSigningInfo(sdClass, signingDetails);
                if (si != null) {
                    try {
                        info.signingInfo = si;
                    } catch (Throwable t) {
                        System.out.println("[CapCut Signature Report] Setup note: PackageInfo.signingInfo field assignment failed: " + t.getClass().getSimpleName());
                    }
                }
            }
        } catch (Throwable t) {
            System.out.println("[CapCut Signature Report] Setup note: spoofSigningInfo failed: " + t.getClass().getSimpleName());
        }
    }

    private static Object createSigningDetails(Class<?> sdClass, Signature sig) {
        try {
            Class<?> builderClass = Class.forName("android.content.pm.SigningDetails$Builder");
            Object builder = builderClass.getConstructor().newInstance();
            builderClass.getDeclaredMethod("setSignatures", Signature[].class)
                .invoke(builder, (Object) new Signature[]{sig});
            builderClass.getDeclaredMethod("setSignatureSchemeVersion", int.class)
                .invoke(builder, 1);
            return builderClass.getDeclaredMethod("build").invoke(builder);
        } catch (Throwable t) {
            System.out.println("[CapCut Signature Report] Setup note: SigningDetails$Builder failed: " + t.getClass().getSimpleName());
            return createSigningDetailsViaConstructor(sdClass, sig);
        }
    }

    private static Object createSigningDetailsViaConstructor(Class<?> sdClass, Signature sig) {
        try {
            for (Constructor<?> c : sdClass.getDeclaredConstructors()) {
                c.setAccessible(true);
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 2 && p[0] == Signature[].class && p[1] == int.class) {
                    try {
                        return c.newInstance(new Signature[]{sig}, 1);
                    } catch (Throwable t) {
                        System.out.println("[CapCut Signature Report] Setup note: SigningDetails constructor failed: " + t.getClass().getSimpleName());
                        return null;
                    }
                }
            }
            System.out.println("[CapCut Signature Report] Setup note: SigningDetails constructor failed: NoSuchMethodException");
        } catch (Throwable t) {
            System.out.println("[CapCut Signature Report] Setup note: SigningDetails constructor failed: " + t.getClass().getSimpleName());
        }
        return null;
    }

    @android.annotation.SuppressLint("NewApi")
    private static SigningInfo createSigningInfo(Class<?> sdClass, Object signingDetails) {
        try {
            Constructor<SigningInfo> c = SigningInfo.class.getDeclaredConstructor(sdClass);
            c.setAccessible(true);
            return c.newInstance(signingDetails);
        } catch (Throwable t) {
            System.out.println("[CapCut Signature Report] Setup note: SigningInfo constructor failed: " + t.getClass().getSimpleName());
            return createSigningInfoFallback(signingDetails);
        }
    }

    @android.annotation.SuppressLint({"NewApi", "SoonBlockedPrivateApi"})
    private static SigningInfo createSigningInfoFallback(Object signingDetails) {
        try {
            SigningInfo si = new SigningInfo();
            Field f = SigningInfo.class.getDeclaredField("mSigningDetails");
            f.setAccessible(true);
            f.set(si, signingDetails);
            return si;
        } catch (Throwable t) {
            System.out.println("[CapCut Signature Report] Setup note: SigningInfo field assignment failed: " + t.getClass().getSimpleName());
            return null;
        }
    }

    private static byte[] hexToBytes(String s) {
        int len = s.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2)
            data[i / 2] = (byte) ((Character.digit(s.charAt(i), 16) << 4) + Character.digit(s.charAt(i+1), 16));
        return data;
    }
}
