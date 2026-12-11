// SPDX-License-Identifier: GPL-3.0-only
// Structural DEX anchor design adapted from zopulus/coogle NavigationBinding & GateBinding
// (GPL-3.0, see THIRD_PARTY_NOTICES.md).
package dev.mokomis.oppopilot.google.hook;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure-Java DEX structural resolver for R8-obfuscated ColorOS 17.0.1+ {@code OplusLauncher.apk}.
 *
 * <p>On tablets (such as OPD2515), the bottom gesture bar lives in Launcher's Taskbar rather than
 * SystemUI's NavigationBar, and ColorOS 17.0.1 obfuscates {@code FeatureOption} and
 * {@code OplusCuiInputConsumer}. This scanner reads the launcher APK's DEX files once at startup
 * using unobfuscated anchors ({@code OplusHideNavHandleController$INSTANCE}, log strings, and
 * framework signatures) to bind the renamed gates, starter, long-press listener, and callers to
 * deoptimize — with zero native libraries or external dependencies.
 */
final class LauncherDexScanner {
  private LauncherDexScanner() {}

  private static final String HANDLE_DESC =
      "Lcom/android/launcher3/circlesearch/OplusHideNavHandleController$INSTANCE;";
  private static final String HANDLE_METHOD = "isSupportCircleToSearchHandle";
  private static final String STR_START = "startCircleToSearch, type: ";
  private static final String STR_CORNER = "circle_to_search_corner_assist_enable_navi";
  private static final String STR_CUI_CHECK = "cui not response, isCUISupport: ";
  private static final String STR_CUI_LONG_PRESS = "cui onLongPress";

  private static final int[] OP_LEN = new int[256];

  static {
    Arrays.fill(OP_LEN, 1);
    int[] len2 = {
      0x02, 0x05, 0x08, 0x13, 0x15, 0x16, 0x19, 0x1a, 0x1c, 0x1f, 0x20, 0x22, 0x23, 0x29
    };
    for (int op : len2) OP_LEN[op] = 2;
    for (int op = 0x2d; op <= 0x3d; op++) OP_LEN[op] = 2;
    for (int op = 0x44; op <= 0x6d; op++) OP_LEN[op] = 2;
    for (int op = 0x90; op <= 0xaf; op++) OP_LEN[op] = 2;
    for (int op = 0xd0; op <= 0xe2; op++) OP_LEN[op] = 2;
    int[] len3 = {
      0x03, 0x06, 0x09, 0x14, 0x17, 0x1b, 0x24, 0x25, 0x26, 0x2a, 0x2b, 0x2c, 0xfa, 0xfb, 0xfc,
      0xfd, 0xfe, 0xff
    };
    for (int op : len3) OP_LEN[op] = 3;
    for (int op = 0x6e; op <= 0x72; op++) OP_LEN[op] = 3;
    for (int op = 0x74; op <= 0x78; op++) OP_LEN[op] = 3;
    OP_LEN[0x18] = 5;
  }

  static final class Result {
    final Method circleGate;
    final Method hiddenGate;
    final Method geminiGate;
    final Method handleSupport;
    final Method cuiSupportGate;
    final Method cuiStarter;
    final Method cuiLongPress;
    final Class<?> cuiConsumerClass;
    final Field navHolder;
    final Method navHolderGet;
    final List<Method> navPredicates;
    final List<Executable> callers;

    Result(
        Method circleGate,
        Method hiddenGate,
        Method geminiGate,
        Method handleSupport,
        Method cuiSupportGate,
        Method cuiStarter,
        Method cuiLongPress,
        Class<?> cuiConsumerClass,
        Field navHolder,
        Method navHolderGet,
        List<Method> navPredicates,
        List<Executable> callers) {
      this.circleGate = circleGate;
      this.hiddenGate = hiddenGate;
      this.geminiGate = geminiGate;
      this.handleSupport = handleSupport;
      this.cuiSupportGate = cuiSupportGate;
      this.cuiStarter = cuiStarter;
      this.cuiLongPress = cuiLongPress;
      this.cuiConsumerClass = cuiConsumerClass;
      this.navHolder = navHolder;
      this.navHolderGet = navHolderGet;
      this.navPredicates = navPredicates;
      this.callers = callers;
    }

    boolean navEligible() throws Exception {
      if (navHolder == null || navHolderGet == null || navPredicates.size() != 3) return false;
      Object nav = navHolderGet.invoke(navHolder.get(null));
      if (nav == null) return false;
      for (Method pred : navPredicates) {
        if (!Boolean.TRUE.equals(pred.invoke(nav))) return false;
      }
      return true;
    }
  }

  static Result resolve(ClassLoader cl) {
    File apk = findApkFile(cl);
    if (apk == null || !apk.isFile()) {
      HookEnv.info("launcher APK path unavailable for DEX scan");
      return null;
    }
    try (ZipFile zip = new ZipFile(apk)) {
      List<DexScan> scans = new ArrayList<>();
      Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry e = entries.nextElement();
        String name = e.getName();
        if (name.startsWith("classes") && name.endsWith(".dex") && !name.contains("/")) {
          scans.add(parseDex(readAll(zip.getInputStream(e))));
        }
      }
      if (scans.isEmpty()) return null;

      MethodScan handleScan = null;
      List<MethodScan> starters = new ArrayList<>();
      List<MethodScan> observers = new ArrayList<>();
      List<MethodScan> cuiChecks = new ArrayList<>();
      List<MethodScan> longPresses = new ArrayList<>();

      for (DexScan ds : scans) {
        if (ds.handleScan != null) handleScan = ds.handleScan;
        starters.addAll(ds.starters);
        observers.addAll(ds.observers);
        cuiChecks.addAll(ds.cuiChecks);
        longPresses.addAll(ds.longPresses);
      }

      if (handleScan == null || starters.size() != 1) {
        HookEnv.info(
            "launcher DEX anchors incomplete (handle="
                + (handleScan != null)
                + " starters="
                + starters.size()
                + ")");
        return null;
      }

      List<MethodRef> hiddenRefs = filterZeroBool(handleScan.staticInvokes, null);
      List<MethodRef> predRefs = filterZeroBool(handleScan.instanceInvokes, null);
      if (hiddenRefs.size() != 1 || predRefs.size() != 3) return null;
      MethodRef hiddenRef = hiddenRefs.get(0);
      String featuresDesc = hiddenRef.owner;
      String navDesc = predRefs.get(0).owner;
      for (MethodRef p : predRefs) if (!navDesc.equals(p.owner)) return null;

      List<FieldRef> holderRefs = new ArrayList<>();
      for (FieldRef f : handleScan.sgets) {
        if (navDesc.equals(f.owner)) holderRefs.add(f);
      }
      if (holderRefs.size() != 1) return null;

      MethodScan starterScan = starters.get(0);
      List<MethodRef> circleRefs = filterZeroBool(starterScan.staticInvokes, featuresDesc);
      if (circleRefs.size() != 1) return null;
      MethodRef circleRef = circleRefs.get(0);

      MethodRef geminiRef = null;
      if (observers.size() == 1) {
        List<MethodRef> geminiRefs = filterZeroBool(observers.get(0).staticInvokes, featuresDesc);
        if (geminiRefs.size() == 1) geminiRef = geminiRefs.get(0);
      }

      MethodRef cuiSupportRef = null;
      if (cuiChecks.size() == 1) {
        List<MethodRef> allCuiCalls = new ArrayList<>(cuiChecks.get(0).staticInvokes);
        allCuiCalls.addAll(cuiChecks.get(0).instanceInvokes);
        List<MethodRef> supportRefs = filterZeroBool(allCuiCalls, starterScan.self.owner);
        if (supportRefs.size() == 1) cuiSupportRef = supportRefs.get(0);
      }

      MethodScan lpScan = longPresses.size() == 1 ? longPresses.get(0) : null;
      String consumerDesc = null;
      if (lpScan != null) {
        for (MethodRef call : lpScan.instanceInvokes) {
          if (!call.owner.startsWith("Landroid/")
              && !call.owner.startsWith("Ljava/")
              && call.params.length == 1
              && "Landroid/view/MotionEvent;".equals(call.params[0])
              && "V".equals(call.ret)) {
            consumerDesc = call.owner;
            break;
          }
        }
      }

      Set<MethodRef> targetGates = new HashSet<>();
      targetGates.add(circleRef);
      targetGates.add(hiddenRef);
      targetGates.add(handleScan.self);
      if (geminiRef != null) targetGates.add(geminiRef);
      if (cuiSupportRef != null) targetGates.add(cuiSupportRef);

      Set<MethodRef> callerRefs = new LinkedHashSet<>();
      for (DexScan ds : scans) ds.collectCallers(targetGates, callerRefs);

      Method circleMethod = resolveMethod(cl, circleRef);
      Method hiddenMethod = resolveMethod(cl, hiddenRef);
      Method geminiMethod = geminiRef == null ? null : resolveMethod(cl, geminiRef);
      Method handleMethod = resolveMethod(cl, handleScan.self);
      Method cuiSupportMethod = cuiSupportRef == null ? null : resolveMethod(cl, cuiSupportRef);
      Method cuiStarterMethod = resolveMethod(cl, starterScan.self);
      Method cuiLongPressMethod = lpScan == null ? null : resolveMethod(cl, lpScan.self);
      Class<?> consumerClass = consumerDesc == null ? null : resolveClass(cl, consumerDesc);

      Field navHolder = resolveField(cl, holderRefs.get(0));
      Method navHolderGet = navHolder.getType().getMethod("get");
      navHolderGet.setAccessible(true);
      List<Method> navPreds = new ArrayList<>();
      for (MethodRef p : predRefs) navPreds.add(resolveMethod(cl, p));

      List<Executable> callers = new ArrayList<>();
      for (MethodRef cr : callerRefs) {
        try {
          Executable ex = resolveExecutable(cl, cr);
          if (ex != null
              && !Modifier.isAbstract(ex.getModifiers())
              && !Modifier.isNative(ex.getModifiers())) {
            callers.add(ex);
          }
        } catch (Throwable ignored) {
        }
      }

      return new Result(
          circleMethod,
          hiddenMethod,
          geminiMethod,
          handleMethod,
          cuiSupportMethod,
          cuiStarterMethod,
          cuiLongPressMethod,
          consumerClass,
          navHolder,
          navHolderGet,
          navPreds,
          callers);
    } catch (Throwable t) {
      HookEnv.error("launcher DEX scan failed", t);
      return null;
    }
  }

  @android.annotation.SuppressLint({"BlockedPrivateApi", "PrivateApi", "DiscouragedPrivateApi"})
  private static File findApkFile(ClassLoader cl) {
    try {
      Object pathList =
          HookEnv.field(Class.forName("dalvik.system.BaseDexClassLoader"), "pathList").get(cl);
      Object[] elements =
          (Object[]) HookEnv.field(pathList.getClass(), "dexElements").get(pathList);
      if (elements != null) {
        for (Object el : elements) {
          if (el == null) continue;
          Field pathField = HookEnv.field(el.getClass(), "path");
          Object p = pathField == null ? null : pathField.get(el);
          if (p instanceof File && ((File) p).getName().endsWith(".apk") && ((File) p).isFile()) {
            return (File) p;
          }
        }
      }
    } catch (Throwable ignored) {
    }
    File fallback = new File("/system_ext/priv-app/OplusLauncher/OplusLauncher.apk");
    return fallback.isFile() ? fallback : null;
  }

  private static byte[] readAll(InputStream in) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
    byte[] buf = new byte[32768];
    for (int n; (n = in.read(buf)) >= 0; ) out.write(buf, 0, n);
    return out.toByteArray();
  }

  private static List<MethodRef> filterZeroBool(List<MethodRef> list, String ownerFilter) {
    List<MethodRef> out = new ArrayList<>();
    for (MethodRef m : list) {
      if (m.params.length == 0
          && "Z".equals(m.ret)
          && (ownerFilter == null || ownerFilter.equals(m.owner))
          && !out.contains(m)) {
        out.add(m);
      }
    }
    return out;
  }

  private static final class MethodRef {
    final String owner, name, ret;
    final String[] params;
    private final int hash;

    MethodRef(String owner, String name, String[] params, String ret) {
      this.owner = owner;
      this.name = name;
      this.params = params;
      this.ret = ret;
      this.hash = Objects.hash(owner, name, ret, Arrays.hashCode(params));
    }

    @Override
    public int hashCode() {
      return hash;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (!(o instanceof MethodRef)) return false;
      MethodRef m = (MethodRef) o;
      return owner.equals(m.owner)
          && name.equals(m.name)
          && ret.equals(m.ret)
          && Arrays.equals(params, m.params);
    }
  }

  private static final class FieldRef {
    final String owner, name;

    FieldRef(String owner, String name) {
      this.owner = owner;
      this.name = name;
    }

    @Override
    public int hashCode() {
      return Objects.hash(owner, name);
    }

    @Override
    public boolean equals(Object o) {
      if (!(o instanceof FieldRef)) return false;
      FieldRef f = (FieldRef) o;
      return owner.equals(f.owner) && name.equals(f.name);
    }
  }

  private static final class MethodScan {
    final MethodRef self;
    final List<MethodRef> staticInvokes;
    final List<MethodRef> instanceInvokes;
    final List<FieldRef> sgets;

    MethodScan(
        MethodRef self,
        List<MethodRef> staticInvokes,
        List<MethodRef> instanceInvokes,
        List<FieldRef> sgets) {
      this.self = self;
      this.staticInvokes = staticInvokes;
      this.instanceInvokes = instanceInvokes;
      this.sgets = sgets;
    }
  }

  private static final class DexScan {
    final byte[] dex;
    final ByteBuffer bb;
    final MethodRef[] methods;
    final FieldRef[] fields;
    final int clsSize, clsOff;
    MethodScan handleScan;
    final List<MethodScan> starters = new ArrayList<>();
    final List<MethodScan> observers = new ArrayList<>();
    final List<MethodScan> cuiChecks = new ArrayList<>();
    final List<MethodScan> longPresses = new ArrayList<>();

    DexScan(byte[] dex, ByteBuffer bb, MethodRef[] methods, FieldRef[] fields, int clsSize, int clsOff) {
      this.dex = dex;
      this.bb = bb;
      this.methods = methods;
      this.fields = fields;
      this.clsSize = clsSize;
      this.clsOff = clsOff;
    }

    void collectCallers(Set<MethodRef> targets, Set<MethodRef> out) {
      BitSet targetIds = new BitSet(methods.length);
      boolean any = false;
      for (int i = 0; i < methods.length; i++) {
        if (targets.contains(methods[i])) {
          targetIds.set(i);
          any = true;
        }
      }
      if (!any) return;
      int[] off = new int[1];
      for (int ci = 0; ci < clsSize; ci++) {
        int cdOff = bb.getInt(clsOff + ci * 32 + 24);
        if (cdOff == 0) continue;
        off[0] = cdOff;
        int sfCnt = uleb(dex, off);
        int ifCnt = uleb(dex, off);
        int dmCnt = uleb(dex, off);
        int vmCnt = uleb(dex, off);
        for (int k = 0; k < sfCnt + ifCnt; k++) {
          uleb(dex, off);
          uleb(dex, off);
        }
        for (int pass = 0; pass < 2; pass++) {
          int count = pass == 0 ? dmCnt : vmCnt;
          int mid = 0;
          for (int k = 0; k < count; k++) {
            mid += uleb(dex, off);
            uleb(dex, off); // access flags
            int codeOff = uleb(dex, off);
            if (codeOff == 0) continue;
            MethodRef self = methods[mid];
            if ("<clinit>".equals(self.name)) continue;
            if (invokesAny(bb, codeOff, targetIds)) out.add(self);
          }
        }
      }
    }
  }

  private static DexScan parseDex(byte[] dex) {
    ByteBuffer bb = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);
    int strSize = bb.getInt(56), strOff = bb.getInt(60);
    int typeSize = bb.getInt(64), typeOff = bb.getInt(68);
    int protoSize = bb.getInt(72), protoOff = bb.getInt(76);
    int fieldSize = bb.getInt(80), fieldOff = bb.getInt(84);
    int methSize = bb.getInt(88), methOff = bb.getInt(92);
    int clsSize = bb.getInt(96), clsOff = bb.getInt(100);

    String[] strings = new String[strSize];
    int sidStart = -1, sidCorner = -1, sidCuiCheck = -1, sidCuiLp = -1;
    int[] pos = new int[1];
    for (int i = 0; i < strSize; i++) {
      pos[0] = bb.getInt(strOff + i * 4);
      uleb(dex, pos); // utf16 len
      int start = pos[0];
      int end = start;
      while (end < dex.length && dex[end] != 0) end++;
      String s = new String(dex, start, end - start, StandardCharsets.UTF_8);
      strings[i] = s;
      if (STR_START.equals(s)) sidStart = i;
      else if (STR_CORNER.equals(s)) sidCorner = i;
      else if (STR_CUI_CHECK.equals(s)) sidCuiCheck = i;
      else if (STR_CUI_LONG_PRESS.equals(s)) sidCuiLp = i;
    }

    String[] types = new String[typeSize];
    for (int i = 0; i < typeSize; i++) types[i] = strings[bb.getInt(typeOff + i * 4)];

    String[][] protoParams = new String[protoSize][];
    String[] protoRet = new String[protoSize];
    String[] empty = new String[0];
    for (int i = 0; i < protoSize; i++) {
      int base = protoOff + i * 12;
      protoRet[i] = types[bb.getInt(base + 4)];
      int pOff = bb.getInt(base + 8);
      if (pOff == 0) {
        protoParams[i] = empty;
      } else {
        int psz = bb.getInt(pOff);
        String[] ps = new String[psz];
        for (int k = 0; k < psz; k++) ps[k] = types[bb.getShort(pOff + 4 + k * 2) & 0xffff];
        protoParams[i] = ps;
      }
    }

    MethodRef[] methods = new MethodRef[methSize];
    for (int i = 0; i < methSize; i++) {
      int base = methOff + i * 8;
      int cIdx = bb.getShort(base) & 0xffff;
      int pIdx = bb.getShort(base + 2) & 0xffff;
      int nIdx = bb.getInt(base + 4);
      methods[i] = new MethodRef(types[cIdx], strings[nIdx], protoParams[pIdx], protoRet[pIdx]);
    }

    FieldRef[] fields = new FieldRef[fieldSize];
    for (int i = 0; i < fieldSize; i++) {
      int base = fieldOff + i * 8;
      int cIdx = bb.getShort(base) & 0xffff;
      int nIdx = bb.getInt(base + 4);
      fields[i] = new FieldRef(types[cIdx], strings[nIdx]);
    }

    DexScan scan = new DexScan(dex, bb, methods, fields, clsSize, clsOff);
    int[] off = new int[1];
    for (int ci = 0; ci < clsSize; ci++) {
      int cdOff = bb.getInt(clsOff + ci * 32 + 24);
      if (cdOff == 0) continue;
      off[0] = cdOff;
      int sfCnt = uleb(dex, off);
      int ifCnt = uleb(dex, off);
      int dmCnt = uleb(dex, off);
      int vmCnt = uleb(dex, off);
      for (int k = 0; k < sfCnt + ifCnt; k++) {
        uleb(dex, off);
        uleb(dex, off);
      }
      for (int pass = 0; pass < 2; pass++) {
        int count = pass == 0 ? dmCnt : vmCnt;
        int mid = 0;
        for (int k = 0; k < count; k++) {
          mid += uleb(dex, off);
          uleb(dex, off);
          int codeOff = uleb(dex, off);
          if (codeOff == 0) continue;
          MethodRef self = methods[mid];
          boolean isHandle =
              HANDLE_DESC.equals(self.owner)
                  && HANDLE_METHOD.equals(self.name)
                  && self.params.length == 0
                  && "Z".equals(self.ret);
          boolean maybeStarter =
              sidStart >= 0
                  && self.params.length == 2
                  && "I".equals(self.params[0])
                  && "Landroid/content/Context;".equals(self.params[1])
                  && "V".equals(self.ret);
          boolean maybeObserver =
              sidCorner >= 0
                  && self.params.length == 1
                  && "Landroid/content/Context;".equals(self.params[0])
                  && "I".equals(self.ret);
          boolean maybeCuiCheck = sidCuiCheck >= 0 && "Z".equals(self.ret);
          boolean maybeLongPress =
              sidCuiLp >= 0
                  && "onLongPress".equals(self.name)
                  && self.params.length == 1
                  && "Landroid/view/MotionEvent;".equals(self.params[0]);
          if (!isHandle && !maybeStarter && !maybeObserver && !maybeCuiCheck && !maybeLongPress)
            continue;

          int mask = scanStrings(bb, codeOff, sidStart, sidCorner, sidCuiCheck, sidCuiLp);
          if (isHandle) {
            scan.handleScan = fullScan(bb, codeOff, self, methods, fields);
          }
          if (maybeStarter && (mask & 1) != 0) {
            scan.starters.add(fullScan(bb, codeOff, self, methods, fields));
          }
          if (maybeObserver && (mask & 2) != 0) {
            scan.observers.add(fullScan(bb, codeOff, self, methods, fields));
          }
          if (maybeCuiCheck && (mask & 4) != 0) {
            scan.cuiChecks.add(fullScan(bb, codeOff, self, methods, fields));
          }
          if (maybeLongPress && (mask & 8) != 0) {
            scan.longPresses.add(fullScan(bb, codeOff, self, methods, fields));
          }
        }
      }
    }
    return scan;
  }

  private static int scanStrings(ByteBuffer bb, int codeOff, int s0, int s1, int s2, int s3) {
    int insnsSize = bb.getInt(codeOff + 12);
    int base = codeOff + 16;
    int mask = 0;
    int i = 0;
    while (i < insnsSize) {
      int u = bb.getShort(base + i * 2) & 0xffff;
      if (u == 0x0100) {
        int sz = bb.getShort(base + (i + 1) * 2) & 0xffff;
        i += sz * 2 + 4;
        continue;
      } else if (u == 0x0200) {
        int sz = bb.getShort(base + (i + 1) * 2) & 0xffff;
        i += sz * 4 + 2;
        continue;
      } else if (u == 0x0300) {
        int ew = bb.getShort(base + (i + 1) * 2) & 0xffff;
        int cnt = bb.getInt(base + (i + 2) * 2);
        i += (cnt * ew + 1) / 2 + 4;
        continue;
      }
      int op = u & 0xff;
      if (op == 0x1a || op == 0x1b) {
        int sid = op == 0x1a ? (bb.getShort(base + (i + 1) * 2) & 0xffff) : bb.getInt(base + (i + 1) * 2);
        if (sid == s0) mask |= 1;
        else if (sid == s1) mask |= 2;
        else if (sid == s2) mask |= 4;
        else if (sid == s3) mask |= 8;
      }
      i += OP_LEN[op];
    }
    return mask;
  }

  private static boolean invokesAny(ByteBuffer bb, int codeOff, BitSet targetIds) {
    int insnsSize = bb.getInt(codeOff + 12);
    int base = codeOff + 16;
    int i = 0;
    while (i < insnsSize) {
      int u = bb.getShort(base + i * 2) & 0xffff;
      if (u == 0x0100) {
        int sz = bb.getShort(base + (i + 1) * 2) & 0xffff;
        i += sz * 2 + 4;
        continue;
      } else if (u == 0x0200) {
        int sz = bb.getShort(base + (i + 1) * 2) & 0xffff;
        i += sz * 4 + 2;
        continue;
      } else if (u == 0x0300) {
        int ew = bb.getShort(base + (i + 1) * 2) & 0xffff;
        int cnt = bb.getInt(base + (i + 2) * 2);
        i += (cnt * ew + 1) / 2 + 4;
        continue;
      }
      int op = u & 0xff;
      if ((op >= 0x6e && op <= 0x72) || (op >= 0x74 && op <= 0x78)) {
        int mid = bb.getShort(base + (i + 1) * 2) & 0xffff;
        if (targetIds.get(mid)) return true;
      }
      i += OP_LEN[op];
    }
    return false;
  }

  private static MethodScan fullScan(
      ByteBuffer bb, int codeOff, MethodRef self, MethodRef[] methods, FieldRef[] fields) {
    int insnsSize = bb.getInt(codeOff + 12);
    int base = codeOff + 16;
    Set<MethodRef> statics = new LinkedHashSet<>();
    Set<MethodRef> instances = new LinkedHashSet<>();
    Set<FieldRef> sgets = new LinkedHashSet<>();
    int i = 0;
    while (i < insnsSize) {
      int u = bb.getShort(base + i * 2) & 0xffff;
      if (u == 0x0100) {
        int sz = bb.getShort(base + (i + 1) * 2) & 0xffff;
        i += sz * 2 + 4;
        continue;
      } else if (u == 0x0200) {
        int sz = bb.getShort(base + (i + 1) * 2) & 0xffff;
        i += sz * 4 + 2;
        continue;
      } else if (u == 0x0300) {
        int ew = bb.getShort(base + (i + 1) * 2) & 0xffff;
        int cnt = bb.getInt(base + (i + 2) * 2);
        i += (cnt * ew + 1) / 2 + 4;
        continue;
      }
      int op = u & 0xff;
      if (op == 0x71 || op == 0x77) {
        int mid = bb.getShort(base + (i + 1) * 2) & 0xffff;
        if (mid < methods.length) statics.add(methods[mid]);
      } else if ((op >= 0x6e && op <= 0x72) || (op >= 0x74 && op <= 0x78)) {
        int mid = bb.getShort(base + (i + 1) * 2) & 0xffff;
        if (mid < methods.length) instances.add(methods[mid]);
      } else if (op >= 0x60 && op <= 0x66) {
        int fid = bb.getShort(base + (i + 1) * 2) & 0xffff;
        if (fid < fields.length) sgets.add(fields[fid]);
      }
      i += OP_LEN[op];
    }
    return new MethodScan(
        self, new ArrayList<>(statics), new ArrayList<>(instances), new ArrayList<>(sgets));
  }

  private static int uleb(byte[] buf, int[] pos) {
    int res = 0, shift = 0, p = pos[0];
    while (true) {
      int b = buf[p++] & 0xff;
      res |= (b & 0x7f) << shift;
      if ((b & 0x80) == 0) break;
      shift += 7;
    }
    pos[0] = p;
    return res;
  }

  private static Class<?> resolveClass(ClassLoader cl, String desc) throws ClassNotFoundException {
    switch (desc) {
      case "V":
        return void.class;
      case "Z":
        return boolean.class;
      case "B":
        return byte.class;
      case "C":
        return char.class;
      case "S":
        return short.class;
      case "I":
        return int.class;
      case "J":
        return long.class;
      case "F":
        return float.class;
      case "D":
        return double.class;
      default:
        if (desc.startsWith("[")) return Class.forName(desc.replace('/', '.'), false, cl);
        if (desc.startsWith("L") && desc.endsWith(";")) {
          return cl.loadClass(desc.substring(1, desc.length() - 1).replace('/', '.'));
        }
        throw new ClassNotFoundException(desc);
    }
  }

  private static Class<?>[] resolveParams(ClassLoader cl, String[] descs)
      throws ClassNotFoundException {
    Class<?>[] out = new Class<?>[descs.length];
    for (int i = 0; i < descs.length; i++) out[i] = resolveClass(cl, descs[i]);
    return out;
  }

  private static Method resolveMethod(ClassLoader cl, MethodRef ref) throws Exception {
    Class<?> c = resolveClass(cl, ref.owner);
    Method m = c.getDeclaredMethod(ref.name, resolveParams(cl, ref.params));
    m.setAccessible(true);
    return m;
  }

  private static Executable resolveExecutable(ClassLoader cl, MethodRef ref) throws Exception {
    Class<?> c = resolveClass(cl, ref.owner);
    Class<?>[] ps = resolveParams(cl, ref.params);
    if ("<init>".equals(ref.name)) {
      Constructor<?> ctor = c.getDeclaredConstructor(ps);
      ctor.setAccessible(true);
      return ctor;
    }
    Method m = c.getDeclaredMethod(ref.name, ps);
    m.setAccessible(true);
    return m;
  }

  private static Field resolveField(ClassLoader cl, FieldRef ref) throws Exception {
    Class<?> c = resolveClass(cl, ref.owner);
    Field f = c.getDeclaredField(ref.name);
    f.setAccessible(true);
    return f;
  }
}
