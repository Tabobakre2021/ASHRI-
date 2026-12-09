import React from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { X } from 'lucide-react';

interface GlassCardProps {
  children: React.ReactNode;
  className?: string;
  interactive?: boolean;
  onClick?: () => void;
}

export const GlassCard: React.FC<GlassCardProps> = ({
  children,
  className = '',
  interactive = false,
  onClick
}) => {
  if (!interactive) {
    return (
      <div className={`liquid-glass rounded-3xl transition-colors duration-200 ${className}`}>
        {children}
      </div>
    );
  }
  return (
    <motion.div
      whileHover={{ y: -2, scale: 1.005 }}
      whileTap={{ scale: 0.99 }}
      transition={{ duration: 0.18 }}
      onClick={onClick}
      className={`liquid-glass rounded-3xl cursor-pointer transition-colors duration-200 ${className}`}
    >
      {children}
    </motion.div>
  );
};

interface GlassButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: 'primary' | 'secondary' | 'gold' | 'danger' | 'ghost';
  size?: 'sm' | 'md' | 'lg';
}

export const GlassButton: React.FC<GlassButtonProps> = ({
  variant = 'primary',
  size = 'md',
  className = '',
  children,
  disabled,
  ...rest
}) => {
  const variantClasses: Record<NonNullable<GlassButtonProps['variant']>, string> = {
    primary: 'bg-ashri-burgundy text-white hover:bg-[#75101E] shadow-md shadow-ashri-burgundy/25',
    secondary: 'liquid-glass text-ashri-burgundy dark:text-ashri-rose hover:bg-ashri-blush/60 dark:hover:bg-white/10',
    gold: 'bg-ashri-gold text-white hover:bg-[#B28D58] shadow-md shadow-ashri-gold/25',
    danger: 'bg-rose-700 text-white hover:bg-rose-800 shadow-md shadow-rose-700/20',
    ghost: 'hover:bg-black/5 dark:hover:bg-white/10 text-inherit'
  };
  const sizeClasses: Record<NonNullable<GlassButtonProps['size']>, string> = {
    sm: 'px-3 py-1.5 text-xs rounded-xl',
    md: 'px-4 py-2.5 text-sm rounded-2xl',
    lg: 'px-5 py-3 text-base rounded-2xl'
  };

  return (
    <motion.button
      whileHover={disabled ? undefined : { scale: 1.015 }}
      whileTap={disabled ? undefined : { scale: 0.97 }}
      transition={{ duration: 0.15 }}
      disabled={disabled}
      className={`inline-flex items-center justify-center gap-2 font-semibold transition-colors disabled:opacity-45 disabled:cursor-not-allowed ${variantClasses[variant]} ${sizeClasses[size]} ${className}`}
      {...(rest as Record<string, unknown>)}
    >
      {children}
    </motion.button>
  );
};

interface GlassModalProps {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  maxWidth?: string;
}

export const GlassModal: React.FC<GlassModalProps> = ({
  open,
  onClose,
  title,
  children,
  maxWidth = 'max-w-2xl'
}) => {
  return (
    <AnimatePresence>
      {open && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.18 }}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/45 backdrop-blur-sm p-4"
          onClick={onClose}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.95, y: 10 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 8 }}
            transition={{ duration: 0.2 }}
            onClick={(e) => e.stopPropagation()}
            className={`liquid-glass-strong w-full ${maxWidth} rounded-3xl p-6 max-h-[90vh] overflow-y-auto`}
          >
            <div className="flex items-center justify-between gap-4 pb-4 mb-4 border-b border-ashri-rose/25">
              <h3 className="text-lg font-bold text-ashri-burgundy dark:text-ashri-rose">{title}</h3>
              <button
                type="button"
                onClick={onClose}
                className="p-2 rounded-full hover:bg-ashri-burgundy/10 transition-colors"
                aria-label="Close"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            {children}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};

export const GlassInputClass =
  'w-full rounded-2xl px-3.5 py-2.5 text-sm bg-white/75 dark:bg-black/30 border border-ashri-rose/35 focus:border-ashri-burgundy focus:outline-none focus:ring-2 focus:ring-ashri-burgundy/20 transition-all';
