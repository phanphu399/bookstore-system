import { useEffect, useState, type FormEvent } from 'react'
import { useMutation } from '@tanstack/react-query'
import {
  Camera,
  CheckCircle2,
  KeyRound,
  Lock,
  Mail,
  Phone,
  Shield,
  User,
  Sparkles,
  BookOpen,
  Plus,
  X,
  Target,
  FileText,
} from 'lucide-react'
import { meApi } from '@/api/users.ts'
import { errorMessage } from '@/api/client.ts'
import { fieldErrorsFrom } from '@/lib/api-error.ts'
import {
  changePasswordSchema,
  collectFieldErrors,
  profileSchema,
  type FieldErrors,
} from '@/lib/validation.ts'
import { useAuth } from '@/app/hooks/useAuth.ts'
import { useToast } from '@/app/hooks/useToast.ts'
import { Alert } from '@/features/shared/ui/Alert.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { AddressBookSection } from '@/features/address/components/AddressBookSection.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Textarea } from '@/features/shared/ui/Textarea.tsx'
import { StatusBadge } from '@/features/shared/ui/StatusBadge.tsx'
import { UserAvatar } from '@/features/shared/ui/UserAvatar.tsx'
import { MemberLevelCard } from '@/features/shared/components/MemberLevelCard.tsx'

const POPULAR_CATEGORIES = [
  'Lập trình',
  'Khoa học',
  'Kinh tế',
  'Tâm lý học',
  'Kỹ năng sống',
  'Kinh doanh & Khởi nghiệp',
  'Văn học',
  'Ngoại ngữ',
  'Thiếu nhi',
]

const POPULAR_SKILLS = [
  'Java / Spring Boot',
  'AI & Machine Learning',
  'System Design',
  'Clean Code',
  'Tài chính & Đầu tư',
  'Quản trị & Khởi nghiệp',
  'Tâm lý học hành vi',
  'Giao tiếp & Đàm phán',
  'Tiếng Anh giao tiếp',
  'Tư duy phản biện',
]

const READING_LEVEL_OPTIONS = [
  { value: 'ALL_LEVELS', label: 'Tất cả trình độ', desc: 'Đọc mọi thể loại từ cơ bản đến nâng cao' },
  { value: 'BEGINNER', label: 'Mới bắt đầu', desc: 'Tiếp cận nền tảng, dễ hiểu và dễ áp dụng' },
  { value: 'INTERMEDIATE', label: 'Trung cấp', desc: 'Thực chiến, đào sâu nghiệp vụ & tình huống' },
  { value: 'ADVANCED', label: 'Chuyên sâu', desc: 'Kiến trúc, tối ưu chuyên gia & giải pháp cốt lõi' },
]

/** Hồ sơ cá nhân + sở thích AI + đổi mật khẩu — UI/UX hiện đại, responsive, trực quan. */
export function ProfilePage() {
  const { user, refreshUser } = useAuth()
  const toast = useToast()

  const [profile, setProfile] = useState({
    fullName: '',
    phone: '',
    avatarUrl: '',
    preferredCategories: [] as string[],
    interestedSkills: [] as string[],
    readingLevel: 'ALL_LEVELS',
    bio: '',
  })
  const [profileErrors, setProfileErrors] = useState<FieldErrors>({})
  const [customSkill, setCustomSkill] = useState('')

  const [password, setPassword] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' })
  const [passwordErrors, setPasswordErrors] = useState<FieldErrors>({})
  const [passwordError, setPasswordError] = useState<string | null>(null)

  useEffect(() => {
    if (user) {
      setProfile({
        fullName: user.fullName,
        phone: user.phone ?? '',
        avatarUrl: user.avatarUrl ?? '',
        preferredCategories: user.preferredCategories ?? [],
        interestedSkills: user.interestedSkills ?? [],
        readingLevel: user.readingLevel ?? 'ALL_LEVELS',
        bio: user.bio ?? '',
      })
    }
  }, [user])

  const profileMutation = useMutation({
    mutationFn: () =>
      meApi.update({
        fullName: profile.fullName,
        phone: profile.phone || null,
        avatarUrl: profile.avatarUrl || null,
        preferredCategories: profile.preferredCategories,
        interestedSkills: profile.interestedSkills,
        readingLevel: profile.readingLevel,
        bio: profile.bio || null,
      }),
    onSuccess: async () => {
      toast.success('Đã cập nhật thông tin hồ sơ & sở thích AI thành công')
      await refreshUser()
    },
    onError: (error) => {
      setProfileErrors(fieldErrorsFrom(error))
      toast.error('Không thể cập nhật hồ sơ', errorMessage(error))
    },
  })

  const passwordMutation = useMutation({
    mutationFn: () =>
      meApi.changePassword({
        currentPassword: password.currentPassword,
        newPassword: password.newPassword,
      }),
    onSuccess: () => {
      toast.success('Đã đổi mật khẩu thành công')
      setPassword({ currentPassword: '', newPassword: '', confirmPassword: '' })
      setPasswordErrors({})
      setPasswordError(null)
    },
    onError: (error) => {
      setPasswordErrors(fieldErrorsFrom(error))
      setPasswordError(errorMessage(error))
    },
  })

  const handleToggleCategory = (categoryName: string) => {
    setProfile((prev) => {
      const exists = prev.preferredCategories.includes(categoryName)
      const next = exists
        ? prev.preferredCategories.filter((c) => c !== categoryName)
        : [...prev.preferredCategories, categoryName]
      return { ...prev, preferredCategories: next }
    })
  }

  const handleToggleSkill = (skillName: string) => {
    setProfile((prev) => {
      const exists = prev.interestedSkills.includes(skillName)
      const next = exists
        ? prev.interestedSkills.filter((s) => s !== skillName)
        : [...prev.interestedSkills, skillName]
      return { ...prev, interestedSkills: next }
    })
  }

  const handleAddCustomSkill = () => {
    const trimmed = customSkill.trim()
    if (!trimmed) return
    if (!profile.interestedSkills.includes(trimmed)) {
      setProfile((prev) => ({
        ...prev,
        interestedSkills: [...prev.interestedSkills, trimmed],
      }))
    }
    setCustomSkill('')
  }

  const handleRemoveSkill = (skillName: string) => {
    setProfile((prev) => ({
      ...prev,
      interestedSkills: prev.interestedSkills.filter((s) => s !== skillName),
    }))
  }

  const onProfileSubmit = (event: FormEvent) => {
    event.preventDefault()
    const result = collectFieldErrors(profileSchema, profile)
    if (!result.success) {
      setProfileErrors(result.errors)
      return
    }
    setProfileErrors({})
    profileMutation.mutate()
  }

  const onPasswordSubmit = (event: FormEvent) => {
    event.preventDefault()
    setPasswordError(null)
    const result = collectFieldErrors(changePasswordSchema, password)
    if (!result.success) {
      setPasswordErrors(result.errors)
      return
    }
    setPasswordErrors({})
    passwordMutation.mutate()
  }

  return (
    <div className="space-y-6 max-w-5xl mx-auto pb-10">
      {/* Banner hồ sơ người dùng */}
      <div className="relative overflow-hidden rounded-2xl border bg-gradient-to-r from-card via-card to-primary/10 p-6 shadow-xs">
        <div className="flex flex-col sm:flex-row items-center sm:items-start gap-5">
          {/* Avatar preview */}
          <div className="relative group shrink-0">
            <UserAvatar
              name={profile.fullName || user?.fullName || 'User'}
              avatarUrl={profile.avatarUrl}
              size="xl"
              showStatusDot={true}
              className="border-4 border-background shadow-md"
            />
          </div>

          <div className="text-center sm:text-left space-y-1.5 flex-1 min-w-0">
            <div className="flex flex-wrap items-center justify-center sm:justify-start gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-foreground truncate">
                {user?.fullName ?? 'Hồ sơ người dùng'}
              </h1>
              {user && <StatusBadge status={user.status} />}
            </div>
            <p className="text-sm text-muted-foreground flex items-center justify-center sm:justify-start gap-1.5">
              <Mail className="h-3.5 w-3.5" />
              <span>{user?.email}</span>
            </p>
            <div className="flex flex-wrap items-center justify-center sm:justify-start gap-2 pt-1 text-xs">
              <span className="inline-flex items-center gap-1 rounded-full bg-primary/10 px-2.5 py-0.5 font-medium text-primary">
                <Shield className="h-3 w-3" /> {user?.roles?.join(', ') || 'CUSTOMER'}
              </span>
              {user?.phone && (
                <span className="inline-flex items-center gap-1 rounded-full bg-muted px-2.5 py-0.5 text-muted-foreground">
                  <Phone className="h-3 w-3" /> {user.phone}
                </span>
              )}
            </div>

            {/* Tóm tắt nhanh sở thích AI trong Banner */}
            <div className="flex flex-wrap items-center justify-center sm:justify-start gap-2 pt-2 border-t border-border/40 text-xs">
              <span className="font-semibold text-foreground/80 flex items-center gap-1">
                <Sparkles className="h-3.5 w-3.5 text-[#3155E8]" /> Sở thích AI:
              </span>
              {user?.preferredCategories && user.preferredCategories.length > 0 ? (
                user.preferredCategories.slice(0, 3).map((c) => (
                  <span
                    key={c}
                    className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-blue-500/10 text-blue-600 dark:text-blue-400 font-medium"
                  >
                    {c}
                  </span>
                ))
              ) : (
                <span className="text-muted-foreground italic">Chưa chọn danh mục yêu thích</span>
              )}
              {user?.interestedSkills && user.interestedSkills.length > 0 && (
                <span className="inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full bg-indigo-500/10 text-indigo-600 dark:text-indigo-400 font-medium">
                  +{user.interestedSkills.length} kỹ năng quan tâm
                </span>
              )}
            </div>
          </div>
        </div>
      </div>

      {/* Hạng thành viên theo tổng chi tiêu đơn DELIVERED (V59) */}
      <MemberLevelCard
        level={user?.memberLevel}
        totalSpent={user?.totalSpent}
        nextLevel={user?.nextMemberLevel}
        nextThreshold={user?.nextLevelThreshold}
      />

      {/* Cảnh báo khi tài khoản đang bị khoá/vô hiệu hoá — kèm lý do admin đã ghi (docs/03 UC-ADM-05) */}
      {user?.status === 'LOCKED' && (
        <Alert variant="destructive" title="Tài khoản đã bị khoá">
          {user.lockReason
            ? `Lý do: ${user.lockReason}. Vui lòng liên hệ quản trị viên để được mở khoá.`
            : 'Vui lòng liên hệ quản trị viên để được mở khoá.'}
        </Alert>
      )}

      {/* Grid: Thông tin cá nhân & Đổi mật khẩu */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Thông tin cá nhân */}
        <Card>
          <CardHeader>
            <CardTitle className="text-lg font-bold flex items-center gap-2">
              <User className="h-4 w-4 text-primary" />
              Thông tin cá nhân
            </CardTitle>
            <CardDescription>Cập nhật tên hiển thị, số điện thoại và ảnh đại diện</CardDescription>
          </CardHeader>
          <CardContent>
            <form onSubmit={onProfileSubmit} className="space-y-4" noValidate>
              <Field label="Địa chỉ Email">
                <div className="relative">
                  <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input value={user?.email ?? ''} disabled className="pl-9 bg-muted/50 cursor-not-allowed" />
                </div>
              </Field>

              <Field label="Họ và tên" htmlFor="fullName" error={profileErrors.fullName} required>
                <div className="relative">
                  <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="fullName"
                    value={profile.fullName}
                    onChange={(event) => setProfile((current) => ({ ...current, fullName: event.target.value }))}
                    className="pl-9"
                    aria-invalid={Boolean(profileErrors.fullName)}
                  />
                </div>
              </Field>

              <Field label="Số điện thoại" htmlFor="phone" error={profileErrors.phone}>
                <div className="relative">
                  <Phone className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="phone"
                    value={profile.phone}
                    onChange={(event) => setProfile((current) => ({ ...current, phone: event.target.value }))}
                    className="pl-9"
                    placeholder="0912345678"
                    aria-invalid={Boolean(profileErrors.phone)}
                  />
                </div>
              </Field>

              <Field label="URL ảnh đại diện (Avatar)" htmlFor="avatarUrl" error={profileErrors.avatarUrl}>
                <div className="relative">
                  <Camera className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="avatarUrl"
                    value={profile.avatarUrl}
                    onChange={(event) => setProfile((current) => ({ ...current, avatarUrl: event.target.value }))}
                    className="pl-9"
                    placeholder="https://..."
                    aria-invalid={Boolean(profileErrors.avatarUrl)}
                  />
                </div>
              </Field>

              <Button type="submit" className="gap-2" loading={profileMutation.isPending}>
                <CheckCircle2 className="h-4 w-4" />
                Lưu thông tin cá nhân
              </Button>
            </form>
          </CardContent>
        </Card>

        {/* Đổi mật khẩu */}
        <Card className="h-fit">
          <CardHeader>
            <CardTitle className="text-lg font-bold flex items-center gap-2">
              <KeyRound className="h-4 w-4 text-primary" />
              Đổi mật khẩu
            </CardTitle>
            <CardDescription>Bảo mật tài khoản với mật khẩu mới có độ an toàn cao</CardDescription>
          </CardHeader>
          <CardContent>
            <form onSubmit={onPasswordSubmit} className="space-y-4" noValidate>
              {passwordError && <Alert variant="destructive">{passwordError}</Alert>}

              <Field label="Mật khẩu hiện tại" htmlFor="currentPassword" error={passwordErrors.currentPassword} required>
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="currentPassword"
                    type="password"
                    autoComplete="current-password"
                    className="pl-9"
                    value={password.currentPassword}
                    onChange={(event) =>
                      setPassword((current) => ({ ...current, currentPassword: event.target.value }))
                    }
                    aria-invalid={Boolean(passwordErrors.currentPassword)}
                  />
                </div>
              </Field>

              <Field
                label="Mật khẩu mới"
                htmlFor="newPassword"
                error={passwordErrors.newPassword}
                hint="Tối thiểu 8 ký tự, gồm chữ hoa, chữ thường và chữ số"
                required
              >
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="newPassword"
                    type="password"
                    autoComplete="new-password"
                    className="pl-9"
                    value={password.newPassword}
                    onChange={(event) =>
                      setPassword((current) => ({ ...current, newPassword: event.target.value }))
                    }
                    aria-invalid={Boolean(passwordErrors.newPassword)}
                  />
                </div>
              </Field>

              <Field
                label="Xác nhận mật khẩu mới"
                htmlFor="confirmPassword"
                error={passwordErrors.confirmPassword}
                required
              >
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    id="confirmPassword"
                    type="password"
                    autoComplete="new-password"
                    className="pl-9"
                    value={password.confirmPassword}
                    onChange={(event) =>
                      setPassword((current) => ({ ...current, confirmPassword: event.target.value }))
                    }
                    aria-invalid={Boolean(passwordErrors.confirmPassword)}
                  />
                </div>
              </Field>

              <Button type="submit" variant="outline" className="gap-2" loading={passwordMutation.isPending}>
                <KeyRound className="h-4 w-4" />
                Cập nhật mật khẩu
              </Button>
            </form>
          </CardContent>
        </Card>

        {/* Sổ địa chỉ nhận hàng (Bản đồ Leaflet & GPS Shopee-style) */}
        <div className="lg:col-span-2">
          <AddressBookSection
            defaultRecipientName={user?.fullName}
            defaultPhone={user?.phone || ''}
          />
        </div>

        {/* Card: Sở thích đọc sách & Kỹ năng quan tâm (AI Personalization) */}
        <Card className="lg:col-span-2 border-[#3155E8]/30 shadow-xs" id="preferences">
          <CardHeader className="bg-gradient-to-r from-blue-50/50 via-indigo-50/30 to-transparent dark:from-blue-950/20 dark:via-indigo-950/10">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div>
                <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-[#3155E8] mb-1">
                  <Sparkles className="h-4 w-4" />
                  <span>AI Personalization Engine</span>
                </div>
                <CardTitle className="text-xl font-extrabold flex items-center gap-2">
                  <BookOpen className="h-5 w-5 text-[#3155E8]" />
                  Sở thích đọc sách & Kỹ năng quan tâm
                </CardTitle>
                <CardDescription className="text-xs sm:text-sm mt-1">
                  Hệ thống AI sử dụng trực tiếp các thông tin này từ cơ sở dữ liệu để lọc, xếp hạng và cá nhân hóa trang chủ (AI Hyper-Personalized Feed) riêng cho bạn.
                </CardDescription>
              </div>

              <span className="inline-flex items-center gap-1 text-xs font-bold px-3 py-1 rounded-full bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20 w-fit">
                <CheckCircle2 className="h-3.5 w-3.5" />
                Dữ liệu thật 100%
              </span>
            </div>
          </CardHeader>

          <CardContent className="space-y-6 pt-6">
            {/* 1. Danh mục sách yêu thích */}
            <div className="space-y-2.5">
              <label className="text-sm font-bold text-foreground flex items-center gap-2">
                <span>1. Danh mục sách bạn yêu thích</span>
                <span className="text-xs font-normal text-muted-foreground">
                  (Đã chọn {profile.preferredCategories.length})
                </span>
              </label>
              <div className="flex flex-wrap gap-2">
                {POPULAR_CATEGORIES.map((cat) => {
                  const isSelected = profile.preferredCategories.includes(cat)
                  return (
                    <button
                      key={cat}
                      type="button"
                      onClick={() => handleToggleCategory(cat)}
                      className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-bold transition-all duration-200 border ${
                        isSelected
                          ? 'bg-[#3155E8] text-white border-[#3155E8] shadow-xs'
                          : 'bg-muted/40 hover:bg-muted text-foreground border-border/80'
                      }`}
                    >
                      <BookOpen className="h-3 w-3" />
                      <span>{cat}</span>
                      {isSelected && <CheckCircle2 className="h-3 w-3 ml-0.5" />}
                    </button>
                  )
                })}
              </div>
            </div>

            {/* 2. Kỹ năng & Chủ đề quan tâm */}
            <div className="space-y-2.5">
              <label className="text-sm font-bold text-foreground flex items-center justify-between">
                <span className="flex items-center gap-2">
                  <span>2. Kỹ năng & Chủ đề quan tâm</span>
                  <span className="text-xs font-normal text-muted-foreground">
                    (Đã chọn {profile.interestedSkills.length})
                  </span>
                </span>
              </label>

              {/* Danh sách kỹ năng đang chọn */}
              {profile.interestedSkills.length > 0 && (
                <div className="flex flex-wrap gap-1.5 p-3 rounded-xl bg-blue-50/50 dark:bg-blue-950/20 border border-blue-200/60 dark:border-blue-900/40">
                  {profile.interestedSkills.map((skill) => (
                    <span
                      key={skill}
                      className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-card text-[#3155E8] dark:text-blue-300 font-semibold text-xs border border-[#3155E8]/30 shadow-xs"
                    >
                      <span>{skill}</span>
                      <button
                        type="button"
                        onClick={() => handleRemoveSkill(skill)}
                        className="hover:text-destructive transition-colors ml-0.5"
                        title="Xoá kỹ năng này"
                      >
                        <X className="h-3 w-3" />
                      </button>
                    </span>
                  ))}
                </div>
              )}

              {/* Gợi ý kỹ năng phổ biến */}
              <div className="space-y-1.5">
                <span className="text-xs text-muted-foreground font-medium">Gợi ý kỹ năng & chuyên đề nổi bật:</span>
                <div className="flex flex-wrap gap-1.5">
                  {POPULAR_SKILLS.map((skill) => {
                    const isSelected = profile.interestedSkills.includes(skill)
                    if (isSelected) return null
                    return (
                      <button
                        key={skill}
                        type="button"
                        onClick={() => handleToggleSkill(skill)}
                        className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-xs font-medium bg-muted/50 hover:bg-[#3155E8]/10 hover:text-[#3155E8] border border-border/60 transition-colors"
                      >
                        <Plus className="h-3 w-3 text-muted-foreground" />
                        <span>{skill}</span>
                      </button>
                    )
                  })}
                </div>
              </div>

              {/* Nhập kỹ năng tuỳ chọn */}
              <div className="flex items-center gap-2 pt-1">
                <Input
                  value={customSkill}
                  onChange={(e) => setCustomSkill(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      e.preventDefault()
                      handleAddCustomSkill()
                    }
                  }}
                  placeholder="Nhập kỹ năng khác (VD: DevOps, Docker, Thuyết trình...) rồi nhấn Enter"
                  className="max-w-md text-xs"
                />
                <Button
                  type="button"
                  variant="outline"
                  onClick={handleAddCustomSkill}
                  disabled={!customSkill.trim()}
                  className="gap-1 text-xs shrink-0"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Thêm kỹ năng
                </Button>
              </div>
            </div>

            {/* 3. Trình độ đọc sách mong muốn */}
            <div className="space-y-2.5">
              <label className="text-sm font-bold text-foreground flex items-center gap-2">
                <Target className="h-4 w-4 text-[#3155E8]" />
                <span>3. Trình độ đọc sách mong muốn</span>
              </label>
              <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-3">
                {READING_LEVEL_OPTIONS.map((opt) => {
                  const isSelected = profile.readingLevel === opt.value
                  return (
                    <button
                      key={opt.value}
                      type="button"
                      onClick={() => setProfile((p) => ({ ...p, readingLevel: opt.value }))}
                      className={`flex flex-col p-3 rounded-xl border text-left transition-all ${
                        isSelected
                          ? 'border-[#3155E8] bg-[#3155E8]/5 dark:bg-[#3155E8]/15 ring-2 ring-[#3155E8]/30 shadow-xs'
                          : 'border-border/80 hover:border-border hover:bg-muted/40'
                      }`}
                    >
                      <div className="flex items-center justify-between">
                        <span className={`text-xs font-bold ${isSelected ? 'text-[#3155E8]' : 'text-foreground'}`}>
                          {opt.label}
                        </span>
                        {isSelected && <CheckCircle2 className="h-3.5 w-3.5 text-[#3155E8]" />}
                      </div>
                      <span className="text-[11px] text-muted-foreground mt-1 line-clamp-2">
                        {opt.desc}
                      </span>
                    </button>
                  )
                })}
              </div>
            </div>

            {/* 4. Giới thiệu / Mục tiêu đọc sách */}
            <div className="space-y-2">
              <label className="text-sm font-bold text-foreground flex items-center gap-2">
                <FileText className="h-4 w-4 text-[#3155E8]" />
                <span>4. Giới thiệu bản thân & Mục tiêu đọc sách (Bio)</span>
              </label>
              <Textarea
                value={profile.bio}
                onChange={(e) => setProfile((p) => ({ ...p, bio: e.target.value }))}
                placeholder="VD: Đang phấn đấu lên vị trí Tech Lead, cần tập trung nghiên cứu sâu về kiến trúc phần mềm, hệ thống microservices và kỹ năng quản lý đội ngũ..."
                rows={3}
                maxLength={500}
                className="text-xs leading-relaxed"
              />
              <div className="flex justify-between text-[11px] text-muted-foreground">
                <span>AI sẽ dựa trên mục tiêu này để đưa ra lời khuyên sách phù hợp hơn.</span>
                <span>{profile.bio.length}/500</span>
              </div>
            </div>

            {/* Nút lưu hồ sơ sở thích AI */}
            <div className="pt-2 flex items-center justify-end">
              <Button
                type="button"
                onClick={onProfileSubmit}
                loading={profileMutation.isPending}
                className="gap-2 bg-[#3155E8] hover:bg-[#2745c4] text-white px-6 font-bold shadow-md shadow-[#3155E8]/20"
              >
                <Sparkles className="h-4 w-4" />
                Lưu hồ sơ sở thích AI
              </Button>
            </div>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}
