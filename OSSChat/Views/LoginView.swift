import SwiftUI

struct LoginView: View {
    @EnvironmentObject private var app: AppModel
    @State private var email = ""
    @State private var password = ""
    @State private var serverDraft = ""
    @State private var agreed = false
    @State private var showAdvanced = false
    @State private var showConsent = false
    @State private var showRegister = false
    @State private var infoType: InfoType?
    @State private var errorMessage: String?

    init() {}

    var body: some View {
        ZStack {
            Theme.background.ignoresSafeArea()

            ScrollView {
                VStack(spacing: 0) {
                    header
                        .padding(.top, 8)

                    Spacer(minLength: 34)

                    BrandMark(size: 82)
                        .padding(.bottom, 18)

                    Text(L10n.t("app.name", app.effectiveLanguage))
                        .font(.system(size: 30, weight: .bold))
                        .foregroundColor(Theme.primaryText)

                    Text(L10n.t("login.title", app.effectiveLanguage))
                        .font(.system(size: 19, weight: .semibold))
                        .foregroundColor(Theme.primaryText)
                        .padding(.top, 18)

                    Text(L10n.t("login.subtitle", app.effectiveLanguage))
                        .font(.system(size: 13))
                        .foregroundColor(Theme.secondaryText)
                        .padding(.top, 6)

                    form
                        .padding(.top, 28)

                    if let errorMessage {
                        ErrorBanner(message: errorMessage)
                            .padding(.top, 14)
                    }

                    Button(action: signIn) {
                        HStack(spacing: 8) {
                            if app.isAuthenticating {
                                ProgressView()
                                    .progressViewStyle(.circular)
                                    .tint(.white)
                                    .scaleEffect(0.8)
                            }
                            Text(app.isAuthenticating ? L10n.t("login.signingin", app.effectiveLanguage) : L10n.t("login.signin", app.effectiveLanguage))
                        }
                    }
                    .buttonStyle(PrimaryButtonStyle())
                    .disabled(app.isAuthenticating)
                    .opacity(app.isAuthenticating ? 0.75 : 1)
                    .padding(.top, 20)

                    registerLink
                        .padding(.top, 18)

                    Spacer(minLength: 26)

                    legalLinks
                        .padding(.bottom, 22)
                }
                .padding(.horizontal, 26)
                .frame(maxWidth: 520)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboardIfAvailable()
        }
        .onAppear {
            email = app.email
            serverDraft = app.server
            agreed = app.privacyAccepted
            if !app.privacyAccepted {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                    showConsent = true
                }
            }
        }
        .sheet(isPresented: $showConsent) {
            ConsentView()
                .environmentObject(app)
        }
        .sheet(isPresented: $showRegister) {
            RegisterView(initialEmail: email)
                .environmentObject(app)
        }
        .sheet(item: $infoType) { type in
            InfoView(type: type)
                .environmentObject(app)
        }
    }

    private var header: some View {
        HStack {
            HStack(spacing: 9) {
                BrandMark(size: 28)
                Text(L10n.t("app.name", app.effectiveLanguage))
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(Theme.primaryText)
            }
            Spacer()
            LanguageMenu(compact: true)
        }
    }

    private var form: some View {
        VStack(alignment: .leading, spacing: 13) {
            FieldLabel(text: L10n.t("login.email", app.effectiveLanguage))
            InputShell {
                TextField(L10n.t("login.email.placeholder", app.effectiveLanguage), text: $email)
                    .keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never)
                    .disableAutocorrection(true)
            }

            FieldLabel(text: L10n.t("login.password", app.effectiveLanguage))
                .padding(.top, 2)
            InputShell {
                SecureField(L10n.t("login.password.placeholder", app.effectiveLanguage), text: $password)
                    .textInputAutocapitalization(.never)
                    .disableAutocorrection(true)
            }

            Button {
                withAnimation(.easeInOut(duration: 0.2)) { showAdvanced.toggle() }
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: "slider.horizontal.3")
                    Text(L10n.t("login.advanced", app.effectiveLanguage))
                    Image(systemName: showAdvanced ? "chevron.up" : "chevron.down")
                        .font(.system(size: 10, weight: .semibold))
                }
                .font(.system(size: 12))
                .foregroundColor(Theme.secondaryText)
            }
            .buttonStyle(.plain)
            .padding(.top, 4)

            if showAdvanced {
                FieldLabel(text: L10n.t("login.server", app.effectiveLanguage))
                InputShell {
                    TextField(L10n.t("login.server.placeholder", app.effectiveLanguage), text: $serverDraft)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .disableAutocorrection(true)
                }
            }

            Button {
                agreed.toggle()
            } label: {
                HStack(alignment: .top, spacing: 9) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 5, style: .continuous)
                            .stroke(agreed ? Theme.accent : Theme.border, lineWidth: 1.2)
                            .frame(width: 19, height: 19)
                            .background(
                                RoundedRectangle(cornerRadius: 5, style: .continuous)
                                    .fill(agreed ? Theme.accent : Color.clear)
                            )
                        if agreed {
                            Image(systemName: "checkmark")
                                .font(.system(size: 10, weight: .bold))
                                .foregroundColor(.white)
                        }
                    }
                    Text(L10n.t("login.agree", app.effectiveLanguage))
                        .font(.system(size: 12))
                        .foregroundColor(Theme.secondaryText)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .buttonStyle(.plain)
            .padding(.top, 3)
        }
    }

    private var registerLink: some View {
        HStack(spacing: 4) {
            Text(L10n.t("login.noaccount", app.effectiveLanguage))
                .font(.system(size: 12))
                .foregroundColor(Theme.tertiaryText)
            Button {
                dismissKeyboard()
                showRegister = true
            } label: {
                Text(L10n.t("login.register", app.effectiveLanguage))
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(Theme.accent)
            }
            .buttonStyle(.plain)
        }
    }

    private var legalLinks: some View {
        VStack(spacing: 7) {
            HStack(spacing: 5) {
                Text(L10n.t("login.terms", app.effectiveLanguage))
                    .onTapGesture { infoType = .agreement }
                Text(L10n.t("login.and", app.effectiveLanguage))
                Text(L10n.t("login.privacy", app.effectiveLanguage))
                    .onTapGesture { infoType = .privacy }
            }
            .font(.system(size: 11))
            .foregroundColor(Theme.tertiaryText)

            Text("OSS Chat · v\(AppConfig.appVersion)")
                .font(.system(size: 10))
                .foregroundColor(Theme.tertiaryText.opacity(0.8))
        }
    }

    private func signIn() {
        dismissKeyboard()
        errorMessage = nil
        guard agreed else {
            errorMessage = L10n.t("login.agreerequired", app.effectiveLanguage)
            return
        }
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanPassword = password
        guard !cleanEmail.isEmpty, !cleanPassword.isEmpty else {
            errorMessage = L10n.t("login.fillall", app.effectiveLanguage)
            return
        }
        app.privacyAccepted = true
        app.server = APIClient.normalizedServer(serverDraft)

        Task {
            do {
                try await app.login(email: cleanEmail, password: cleanPassword)
            } catch {
                errorMessage = app.friendly(error)
            }
        }
    }
}

struct ConsentView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var infoType: InfoType?

    init() {}

    var body: some View {
        VStack(spacing: 0) {
            VStack(spacing: 12) {
                BrandMark(size: 56)
                Text(L10n.t("login.privacy.title", app.effectiveLanguage))
                    .font(.system(size: 21, weight: .bold))
                    .foregroundColor(Theme.primaryText)
            }
            .padding(.top, 30)

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text(L10n.t("login.privacy.body", app.effectiveLanguage))
                        .font(.system(size: 14))
                        .foregroundColor(Theme.secondaryText)
                        .lineSpacing(5)
                        .fixedSize(horizontal: false, vertical: true)

                    HStack(spacing: 10) {
                        consentLink(L10n.t("login.terms", app.effectiveLanguage)) { infoType = .agreement }
                        consentLink(L10n.t("login.privacy", app.effectiveLanguage)) { infoType = .privacy }
                    }
                }
                .padding(22)
            }

            VStack(spacing: 12) {
                Button {
                    app.privacyAccepted = true
                    dismiss()
                } label: {
                    Text(L10n.t("login.agreecontinue", app.effectiveLanguage))
                }
                .buttonStyle(PrimaryButtonStyle())

                Button {
                    dismiss()
                } label: {
                    Text(L10n.t("login.exit", app.effectiveLanguage))
                        .font(.system(size: 13))
                        .foregroundColor(Theme.secondaryText)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 22)
            .padding(.bottom, 26)
        }
        .background(GlassScreenBackground())
        .interactiveDismissDisabled(true)
        .sheet(item: $infoType) { type in
            InfoView(type: type).environmentObject(app)
        }
    }

    private func consentLink(_ text: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Text(text)
                Image(systemName: "arrow.up.right")
                    .font(.system(size: 10))
            }
            .font(.system(size: 12, weight: .medium))
            .foregroundColor(Theme.accent)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(Theme.card)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Theme.border, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

struct RegisterView: View {
    @EnvironmentObject private var app: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var email = ""
    @State private var code = ""
    @State private var sendingCode = false
    @State private var codeSent = false
    @State private var password = ""
    @State private var confirm = ""
    @State private var errorMessage: String?
    @State private var loading = false

    init(initialEmail: String) {
        _email = State(initialValue: initialEmail)
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text(L10n.t("login.register.title", app.effectiveLanguage))
                    .font(.system(size: 20, weight: .bold))
                    .foregroundColor(Theme.primaryText)
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(Theme.secondaryText)
                        .frame(width: 34, height: 34)
                        .background(Theme.card)
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 22)
            .padding(.top, 20)

            ScrollView {
                VStack(spacing: 13) {
                    Text(L10n.t("login.register.subtitle", app.effectiveLanguage))
                        .font(.system(size: 13))
                        .foregroundColor(Theme.secondaryText)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.bottom, 4)

                    FieldLabel(text: L10n.t("login.nickname", app.effectiveLanguage))
                    InputShell {
                        TextField(L10n.t("login.nickname.placeholder", app.effectiveLanguage), text: $name)
                    }

                    FieldLabel(text: L10n.t("login.email", app.effectiveLanguage))
                    InputShell {
                        TextField(L10n.t("login.email.placeholder", app.effectiveLanguage), text: $email)
                            .keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never)
                            .disableAutocorrection(true)
                    }

                    FieldLabel(text: L10n.t("login.emailCode", app.effectiveLanguage))
                    HStack(spacing: 8) {
                        InputShell {
                            TextField(L10n.t("login.emailCode.placeholder", app.effectiveLanguage), text: $code)
                                .keyboardType(.numberPad)
                                .textInputAutocapitalization(.never)
                                .disableAutocorrection(true)
                        }
                        Button(action: sendCode) {
                            Text(sendingCode
                                 ? L10n.t("login.sendingCode", app.effectiveLanguage)
                                 : (codeSent ? L10n.t("login.codeSent", app.effectiveLanguage) : L10n.t("login.sendCode", app.effectiveLanguage)))
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(codeSent ? Theme.secondaryText : Theme.accent)
                                .padding(.horizontal, 12)
                                .frame(height: 50)
                                .background(Theme.card)
                                .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(Theme.border, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .disabled(sendingCode || loading)
                    }

                    FieldLabel(text: L10n.t("login.password", app.effectiveLanguage))
                    InputShell {
                        SecureField(L10n.t("login.password.placeholder", app.effectiveLanguage), text: $password)
                            .textInputAutocapitalization(.never)
                            .disableAutocorrection(true)
                    }

                    FieldLabel(text: L10n.t("login.confirm", app.effectiveLanguage))
                    InputShell {
                        SecureField(L10n.t("login.confirm.placeholder", app.effectiveLanguage), text: $confirm)
                            .textInputAutocapitalization(.never)
                            .disableAutocorrection(true)
                    }

                    if let errorMessage {
                        ErrorBanner(message: errorMessage)
                    }

                    Button(action: register) {
                        HStack(spacing: 8) {
                            if loading {
                                ProgressView().tint(.white).scaleEffect(0.8)
                            }
                            Text(L10n.t("login.register", app.effectiveLanguage))
                        }
                    }
                    .buttonStyle(PrimaryButtonStyle())
                    .disabled(loading)
                    .opacity(loading ? 0.7 : 1)
                    .padding(.top, 7)
                }
                .padding(.horizontal, 22)
                .padding(.top, 18)
                .padding(.bottom, 26)
            }
        }
        .background(GlassScreenBackground())
        .interactiveDismissDisabled(loading)
    }

    private func sendCode() {
        dismissKeyboard()
        errorMessage = nil
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanEmail.isEmpty else {
            errorMessage = L10n.t("login.fillall", app.effectiveLanguage)
            return
        }
        sendingCode = true
        Task {
            defer { sendingCode = false }
            do {
                try await app.sendEmailCode(email: cleanEmail)
                codeSent = true
            } catch {
                errorMessage = app.friendly(error)
            }
        }
    }

    private func register() {
        dismissKeyboard()
        errorMessage = nil
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleanEmail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanName.isEmpty, !cleanEmail.isEmpty, !password.isEmpty, !confirm.isEmpty else {
            errorMessage = L10n.t("login.fillall", app.effectiveLanguage)
            return
        }
        guard password == confirm else {
            errorMessage = L10n.t("login.passwordmismatch", app.effectiveLanguage)
            return
        }
        guard password.count >= 6 else {
            errorMessage = L10n.t("login.password.tooshort", app.effectiveLanguage)
            return
        }
        let cleanCode = code.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanCode.isEmpty else {
            errorMessage = L10n.t("login.codeRequired", app.effectiveLanguage)
            return
        }
        loading = true
        Task {
            defer { loading = false }
            do {
                try await app.register(name: cleanName, email: cleanEmail, password: password, verificationCode: cleanCode)
                dismiss()
            } catch {
                errorMessage = app.friendly(error)
            }
        }
    }
}
