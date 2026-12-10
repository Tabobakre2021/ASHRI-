import React, { useState } from 'react';
import { motion } from 'framer-motion';
import { AlertCircle, Eye, EyeOff, Globe, Loader2, Lock, Moon, Sparkles, Sun, User } from 'lucide-react';
import { GlassButton, GlassCard, GlassInputClass } from '../components/LiquidGlass';
import { t, type Lang } from '../i18n/strings';

interface LoginPageProps {
  lang: Lang;
  isDark: boolean;
  onToggleLanguage: () => void;
  onToggleDark: () => void;
  onLogin: (username: string, password: string) => Promise<{ ok: boolean; errorMessage?: string }>;
}

export const LoginPage: React.FC<LoginPageProps> = ({
  lang,
  isDark,
  onToggleLanguage,
  onToggleDark,
  onLogin
}) => {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (submitting) return;
    if (!username.trim() || !password) {
      setErrorMsg(t(lang, 'يرجى إدخال اسم المستخدم وكلمة المرور', 'Please enter your username and password'));
      return;
    }
    setSubmitting(true);
    setErrorMsg(null);
    try {
      const res = await onLogin(username.trim(), password);
      if (!res.ok) {
        setErrorMsg(res.errorMessage || t(lang, 'فشل تسجيل الدخول', 'Authentication failed'));
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : t(lang, 'حدث خطأ أثناء تسجيل الدخول', 'Sign-in error'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen w-screen flex flex-col items-center justify-center p-6 relative overflow-hidden">
      <div className="absolute top-5 end-5 flex items-center gap-2 z-20">
        <GlassButton size="sm" variant="secondary" onClick={onToggleLanguage} type="button">
          <Globe className="w-4 h-4" />
          <span>{lang === 'ar' ? 'EN' : 'عربي'}</span>
        </GlassButton>
        <GlassButton size="sm" variant="secondary" onClick={onToggleDark} type="button">
          {isDark ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
        </GlassButton>
      </div>

      <motion.div
        initial={{ opacity: 0, y: 18, scale: 0.98 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.28 }}
        className="w-full max-w-md z-10"
      >
        <GlassCard className="p-8 space-y-6 liquid-glass-strong">
          <div className="flex flex-col items-center text-center space-y-3">
            <div className="w-24 h-24 rounded-3xl bg-white p-2.5 shadow-xl border border-ashri-rose/30 flex items-center justify-center">
              <img src="./ashri-logo.jpg" alt="ASHRI BOUTIQUE" className="w-full h-full object-contain rounded-2xl" />
            </div>
            <div>
              <h1 className="text-2xl font-extrabold text-ashri-burgundy dark:text-ashri-rose tracking-tight">
                أشري بوتيك | ASHRI BOUTIQUE
              </h1>
              <p className="text-xs opacity-75 mt-1 flex items-center justify-center gap-1.5">
                <Sparkles className="w-3.5 h-3.5 text-ashri-gold" />
                {t(lang, 'نظام نقاط البيع والمحاسبة والمخزون', 'POS, Inventory & Financial ERP')}
              </p>
            </div>
          </div>

          {errorMsg && (
            <div
              role="alert"
              className="rounded-2xl p-3.5 bg-rose-500/15 border border-rose-500/35 text-rose-700 dark:text-rose-200 text-xs font-semibold flex items-start gap-2.5"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{errorMsg}</span>
            </div>
          )}

          <form onSubmit={(e) => void handleSubmit(e)} className="space-y-4">
            <label className="block space-y-1.5 text-sm">
              <span className="font-semibold text-xs opacity-85">
                {t(lang, 'اسم المستخدم', 'Username')}
              </span>
              <div className="relative">
                <User className="w-4 h-4 absolute top-3 start-3.5 opacity-60" />
                <input
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  disabled={submitting}
                  autoFocus
                  autoComplete="username"
                  placeholder={t(lang, 'أدخل اسم المستخدم...', 'Enter username...')}
                  className={`${GlassInputClass} ps-10`}
                />
              </div>
            </label>

            <label className="block space-y-1.5 text-sm">
              <span className="font-semibold text-xs opacity-85">
                {t(lang, 'كلمة المرور', 'Password')}
              </span>
              <div className="relative">
                <Lock className="w-4 h-4 absolute top-3 start-3.5 opacity-60" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={submitting}
                  autoComplete="current-password"
                  placeholder={t(lang, 'أدخل كلمة المرور...', 'Enter password...')}
                  className={`${GlassInputClass} ps-10 pe-10`}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((s) => !s)}
                  aria-label={showPassword ? t(lang, 'إخفاء كلمة المرور', 'Hide password') : t(lang, 'إظهار كلمة المرور', 'Show password')}
                  className="absolute top-2.5 end-3 p-1 rounded-lg hover:bg-ashri-burgundy/10 opacity-70 hover:opacity-100 transition-opacity"
                >
                  {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                </button>
              </div>
            </label>

            <GlassButton
              type="submit"
              size="lg"
              disabled={submitting}
              className="w-full"
            >
              {submitting ? (
                <>
                  <Loader2 className="w-5 h-5 animate-spin" />
                  {t(lang, 'جاري التحقق من الحساب...', 'Verifying credentials...')}
                </>
              ) : (
                t(lang, 'تسجيل الدخول', 'Sign In')
              )}
            </GlassButton>
          </form>

          <div className="pt-3 border-t border-ashri-rose/20 text-[11px] opacity-75 text-center space-y-1">
            <p className="font-semibold">{t(lang, 'بيانات الدخول الافتراضية (للتجربة):', 'Default Staff Roles:')}</p>
            <p className="tabular-nums">
              admin / admin123 • manager / manager123 • cashier / cashier123 • accountant / accountant123 • employee / employee123
            </p>
          </div>
        </GlassCard>
      </motion.div>
    </div>
  );
};
