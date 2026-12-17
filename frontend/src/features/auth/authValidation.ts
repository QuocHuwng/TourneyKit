export interface LoginFormValues {
  email: string;
  password: string;
}

export interface RegisterFormValues {
  fullName: string;
  email: string;
  password: string;
  confirmPassword: string;
}

export interface ChangePasswordFormValues {
  currentPassword: string;
  newPassword: string;
  confirmPassword: string;
}

export type FieldErrors<T> = Partial<Record<keyof T, string>>;

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const HAS_UPPER = /[A-Z]/;
const HAS_LOWER = /[a-z]/;
const HAS_DIGIT = /\d/;

export function getPasswordChecks(password: string) {
  return {
    minLength: password.length >= 8,
    hasUpper: HAS_UPPER.test(password),
    hasLower: HAS_LOWER.test(password),
    hasDigit: HAS_DIGIT.test(password),
  };
}

export function validateLoginForm(values: LoginFormValues): FieldErrors<LoginFormValues> {
  const errors: FieldErrors<LoginFormValues> = {};
  const email = values.email.trim();

  if (!email) {
    errors.email = "Vui lòng nhập email.";
  } else if (!EMAIL_REGEX.test(email)) {
    errors.email = "Định dạng email không hợp lệ (VD: ten@company.vn).";
  }

  if (!values.password) {
    errors.password = "Vui lòng nhập mật khẩu.";
  } else if (values.password.length < 6) {
    errors.password = "Mật khẩu phải có ít nhất 6 ký tự.";
  }

  return errors;
}

export function validateRegisterForm(
  values: RegisterFormValues
): FieldErrors<RegisterFormValues> {
  const errors: FieldErrors<RegisterFormValues> = {};
  const fullName = values.fullName.trim();
  const email = values.email.trim();

  if (!fullName) {
    errors.fullName = "Vui lòng nhập họ và tên.";
  } else if (fullName.length < 2) {
    errors.fullName = "Họ và tên phải có ít nhất 2 ký tự.";
  } else if (fullName.length > 150) {
    errors.fullName = "Họ và tên không được vượt quá 150 ký tự.";
  }

  if (!email) {
    errors.email = "Vui lòng nhập email.";
  } else if (!EMAIL_REGEX.test(email)) {
    errors.email = "Định dạng email không hợp lệ (VD: ban@company.vn).";
  } else if (email.length > 190) {
    errors.email = "Email không được vượt quá 190 ký tự.";
  }

  const checks = getPasswordChecks(values.password);
  if (!values.password) {
    errors.password = "Vui lòng nhập mật khẩu.";
  } else if (!checks.minLength) {
    errors.password = "Mật khẩu phải có ít nhất 8 ký tự.";
  } else if (!checks.hasUpper || !checks.hasLower || !checks.hasDigit) {
    errors.password = "Mật khẩu cần có ít nhất 1 chữ hoa, 1 chữ thường và 1 chữ số.";
  } else if (values.password.length > 100) {
    errors.password = "Mật khẩu không được vượt quá 100 ký tự.";
  }

  if (!values.confirmPassword) {
    errors.confirmPassword = "Vui lòng nhập lại mật khẩu để xác nhận.";
  } else if (values.confirmPassword !== values.password) {
    errors.confirmPassword = "Mật khẩu xác nhận không khớp.";
  }

  return errors;
}

export function validateChangePasswordForm(
  values: ChangePasswordFormValues
): FieldErrors<ChangePasswordFormValues> {
  const errors: FieldErrors<ChangePasswordFormValues> = {};

  if (!values.currentPassword) {
    errors.currentPassword = "Vui lòng nhập mật khẩu hiện tại.";
  }

  const checks = getPasswordChecks(values.newPassword);
  if (!values.newPassword) {
    errors.newPassword = "Vui lòng nhập mật khẩu mới.";
  } else if (!checks.minLength) {
    errors.newPassword = "Mật khẩu mới phải có ít nhất 8 ký tự.";
  } else if (!checks.hasUpper || !checks.hasLower || !checks.hasDigit) {
    errors.newPassword = "Mật khẩu mới cần có ít nhất 1 chữ hoa, 1 chữ thường và 1 chữ số.";
  } else if (values.newPassword.length > 100) {
    errors.newPassword = "Mật khẩu mới không được vượt quá 100 ký tự.";
  } else if (values.currentPassword && values.newPassword === values.currentPassword) {
    errors.newPassword = "Mật khẩu mới phải khác mật khẩu hiện tại.";
  }

  if (!values.confirmPassword) {
    errors.confirmPassword = "Vui lòng nhập lại mật khẩu mới để xác nhận.";
  } else if (values.confirmPassword !== values.newPassword) {
    errors.confirmPassword = "Xác nhận mật khẩu mới không khớp.";
  }

  return errors;
}
