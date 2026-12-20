import SensorCore
import SwiftUI

/// Sign-in and device selection, from the server address to the device.
struct SignInView: View {
    @State private var model: SignInModel
    @Environment(\.dismiss) private var dismiss
    @FocusState private var focus: Field?

    private enum Field {
        case address, email, password
    }

    init(app: AppModel) {
        _model = State(initialValue: SignInModel(app: app))
    }

    var body: some View {
        NavigationStack(path: $model.path) {
            Form {
                Section {
                    TextField("Server", text: $model.addressText)
                        .textContentType(.URL)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .focused($focus, equals: .address)
                        .submitLabel(.next)
                        .onSubmit { focus = .email }
                } header: {
                    Text("optiCLOUD")
                } footer: {
                    Text("The address of the optiCLOUD web application.")
                }

                Section {
                    TextField("E-mail address", text: $model.email)
                        .textContentType(.username)
                        .keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .focused($focus, equals: .email)
                        .submitLabel(.next)
                        .onSubmit { focus = .password }
                    SecureField("Password", text: $model.password)
                        .textContentType(.password)
                        .focused($focus, equals: .password)
                        .submitLabel(.go)
                        .onSubmit { Task { await model.signIn() } }
                } header: {
                    Text("Account")
                } footer: {
                    Text("Sign in with your personal optiCLOUD account. The password is not stored.")
                }

                Section {
                    Button {
                        focus = nil
                        Task { await model.signIn() }
                    } label: {
                        HStack {
                            Text("Sign In")
                            Spacer()
                            if model.isWorking && model.path.isEmpty { ProgressView() }
                        }
                    }
                    .disabled(!model.canSignIn)
                }

                if model.offersTrial {
                    Section {
                        NavigationLink(value: SignInStep.register) {
                            Label("Try optiCLOUD", systemImage: "sparkles")
                        }
                    } footer: {
                        Text("No account yet? Create one with a tenant of your own. The app then sets up a device and a dashboard for you.")
                    }
                }
            }
            .navigationTitle("Sign In")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel", role: .cancel) {
                        model.cancel()
                        dismiss()
                    }
                }
            }
            .navigationDestination(for: SignInStep.self) { step in
                switch step {
                case .register: RegisterView(model: model)
                case .activation: ActivationView(model: model)
                case .tenant: TenantListView(model: model)
                case .code: CodeEntryView(model: model)
                case .project: ProjectListView(model: model)
                case .device: DeviceListView(model: model)
                }
            }
        }
        .alert(item: $model.error) { error in
            Alert(
                title: Text(error.message),
                message: error.detail.map(Text.init),
                dismissButton: .default(Text("OK"))
            )
        }
        .task { await model.start() }
        .onChange(of: model.isFinished) { _, finished in
            if finished { dismiss() }
        }
        .interactiveDismissDisabled(model.isWorking)
    }
}

/// Step 3: the tenant, one per role of the user.
struct TenantListView: View {
    let model: SignInModel

    var body: some View {
        List(model.roles) { role in
            Button {
                Task { await model.choose(role) }
            } label: {
                HStack {
                    Text(role.tenantName)
                        .foregroundStyle(.primary)
                    Spacer()
                    if model.isWorking && model.role == role { ProgressView() }
                }
            }
            .disabled(model.isWorking)
        }
        .navigationTitle("Tenant")
    }
}

/// Step 4: the code sent by e-mail, if the tenant requires it.
struct CodeEntryView: View {
    @Bindable var model: SignInModel
    @FocusState private var focused: Bool

    var body: some View {
        Form {
            Section {
                TextField("Code", text: $model.code)
                    .textContentType(.oneTimeCode)
                    .keyboardType(.numberPad)
                    .focused($focused)
            } footer: {
                if model.codeEmail.isEmpty {
                    Text("Enter the code that was sent to you by e-mail.")
                } else {
                    Text("Enter the code that was sent to \(model.codeEmail).")
                }
            }
            Section {
                Button {
                    Task { await model.submitCode() }
                } label: {
                    HStack {
                        Text("Confirm")
                        Spacer()
                        if model.isWorking { ProgressView() }
                    }
                }
                .disabled(model.code.isEmpty || model.isWorking)
                Button("Send New Code") {
                    Task { await model.requestNewCode() }
                }
                .disabled(model.isWorking)
            }
        }
        .navigationTitle("Code")
        .onAppear { focused = true }
    }
}

/// Step 5: the project, with the default project of the role preselected.
struct ProjectListView: View {
    let model: SignInModel

    var body: some View {
        List(model.projects, children: \.childProjects) { project in
            Button {
                Task { await model.chooseProject(project.id) }
            } label: {
                HStack {
                    Text(project.name)
                        .foregroundStyle(.primary)
                    Spacer()
                    if project.id == model.projectId {
                        Image(systemName: "checkmark")
                            .foregroundStyle(.tint)
                            .accessibilityLabel("Current project")
                    }
                }
            }
            .disabled(model.isWorking)
        }
        .overlay {
            if model.isWorking { ProgressView() }
        }
        .navigationTitle("Project")
    }
}

/// "Try optiCLOUD": creates an account with a tenant of its own (see `docs/spec/onboarding.md`, Creating an account).
struct RegisterView: View {
    @Bindable var model: SignInModel
    @FocusState private var focus: Field?
    @State private var showsTerms = false

    private enum Field {
        case email, firstName, lastName
    }

    var body: some View {
        Form {
            switch model.terms {
            case .loading:
                Section {
                    HStack {
                        Text("Reading the terms of use …")
                        Spacer()
                        ProgressView()
                    }
                }
            case .unavailable:
                Section {
                    Label("New accounts cannot be created on this server at the moment.", systemImage: "exclamationmark.circle")
                }
            case .failed(let message):
                Section {
                    Text(message)
                    Button("Try Again") { Task { await model.loadTerms() } }
                }
            case .loaded(let terms):
                form(terms)
            }
        }
        .navigationTitle("Try optiCLOUD")
        .task { await model.loadTerms() }
        .sheet(isPresented: $showsTerms) {
            if case .loaded(let terms) = model.terms {
                TermsView(terms: terms)
            }
        }
    }

    @ViewBuilder private func form(_ terms: Terms) -> some View {
        Section {
            TextField("E-mail address", text: $model.email)
                .textContentType(.emailAddress)
                .keyboardType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .focused($focus, equals: .email)
                .submitLabel(.next)
                .onSubmit { focus = .firstName }
            TextField("First name", text: $model.firstName)
                .textContentType(.givenName)
                .focused($focus, equals: .firstName)
                .submitLabel(.next)
                .onSubmit { focus = .lastName }
            TextField("Last name", text: $model.lastName)
                .textContentType(.familyName)
                .focused($focus, equals: .lastName)
                .submitLabel(.done)
        } footer: {
            Text("optiCLOUD creates a tenant for you and sends you an e-mail to activate the account. There you set your password.")
        }
        .onAppear { if focus == nil { focus = model.email.isEmpty ? .email : .firstName } }

        Section {
            Button {
                focus = nil
                model.hasReadTerms = true
                showsTerms = true
            } label: {
                Label("Terms of Use", systemImage: "doc.text")
            }
            Link(destination: Self.privacyPolicy) {
                Label("Privacy Policy", systemImage: "hand.raised")
            }
            Toggle(isOn: $model.acceptsTerms) {
                Text("I accept the terms of use and the privacy policy of optiMEAS.")
            }
            .disabled(!model.hasReadTerms)
        } footer: {
            if !model.hasReadTerms {
                Text("Read the terms of use first.")
            }
        }

        Section {
            Button {
                focus = nil
                Task { await model.register() }
            } label: {
                HStack {
                    Text("Create Account")
                    Spacer()
                    if model.isWorking { ProgressView() }
                }
            }
            .disabled(!model.canRegister)
        }
    }

    /// The privacy policy of optiMEAS, in German or in English.
    static var privacyPolicy: URL {
        Locale.current.language.languageCode == .german
            ? URL(string: "https://www.optimeas.ch/datenschutz/")!
            : URL(string: "https://www.optimeas.ch/en/datenschutz/")!
    }
}

/// After creating an account: the user activates it from the e-mail and comes back to sign in.
struct ActivationView: View {
    let model: SignInModel

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                Image(systemName: "envelope.badge")
                    .font(.system(size: 56))
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(.tint)
                    .accessibilityHidden(true)
                Text("Check Your E-Mail")
                    .font(.title2.bold())
                    .accessibilityAddTraits(.isHeader)
                Text("We sent an e-mail to \(model.email). Open the link in it and set your password. Then come back here and sign in.")
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                Button {
                    model.signInAfterRegistration()
                } label: {
                    Text("Sign In")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                Button("Wrong Address") {
                    model.correctAddress()
                }
                Text("No e-mail? Look in the spam folder. If an account with this address exists, no e-mail comes; then sign in with it.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            .padding(24)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
        }
        .navigationTitle("Activate Account")
        .navigationBarTitleDisplayMode(.inline)
    }
}
