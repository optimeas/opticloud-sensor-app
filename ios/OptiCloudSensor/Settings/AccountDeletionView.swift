import SensorCore
import SwiftUI

/// Deleting the account of the signed-in user (see `docs/spec/onboarding.md`, Deleting the account).
struct AccountDeletionView: View {
    @Environment(AppModel.self) private var app
    @Environment(SensorService.self) private var service
    @Environment(JournalService.self) private var journal

    private enum Phase: Equatable {
        case loading
        case ready(AccountDeletion)
        case failed(String)
    }

    @State private var phase = Phase.loading
    @State private var password = ""
    @State private var isDeleting = false
    @State private var isConfirming = false
    @State private var problem: String?

    var body: some View {
        Form {
            switch phase {
            case .loading:
                Section {
                    HStack {
                        Text("Reading your account …")
                        Spacer()
                        ProgressView()
                    }
                }
            case .failed(let message):
                Section {
                    Text(message)
                    Button("Try Again") { Task { await load() } }
                }
            case .ready(.askAdministrator):
                Section {
                    Text("An administrator set up your account. To delete it, ask the administrator of your tenant.")
                }
            case .ready(let deletion):
                form(deletion)
            }
        }
        .navigationTitle("Delete Account")
        .task { await load() }
        .confirmationDialog("Delete Account?", isPresented: $isConfirming, titleVisibility: .visible) {
            Button("Delete Account", role: .destructive) { Task { await delete() } }
        } message: {
            Text("This cannot be undone.")
        }
    }

    @ViewBuilder private func form(_ deletion: AccountDeletion) -> some View {
        Section {
            if deletion == .tenant {
                Text("This deletes your account and your tenant with all its users, devices, dashboards, and data.")
            } else {
                Text("This deletes your own account. The tenant and its data stay.")
            }
            Text("It cannot be undone.")
                .bold()
            Link(destination: app.address.url(path: "/legal/account-deletion")) {
                Label("About Deleting an Account", systemImage: "info.circle")
            }
        }

        Section {
            SecureField("Password", text: $password)
                .textContentType(.password)
                .submitLabel(.done)
        } footer: {
            if let problem {
                Text(problem).foregroundStyle(.red)
            } else {
                Text("Enter your password to confirm.")
            }
        }

        Section {
            Button(role: .destructive) {
                isConfirming = true
            } label: {
                HStack {
                    Text("Delete Account")
                    Spacer()
                    if isDeleting { ProgressView() }
                }
            }
            .disabled(password.isEmpty || isDeleting)
        }
    }

    private func load() async {
        guard let client = app.client else { return }
        phase = .loading
        do {
            phase = .ready(try await client.userData().deletion)
        } catch {
            phase = .failed(SignInError.from(error).message)
        }
    }

    private func delete() async {
        guard let client = app.client else { return }
        isDeleting = true
        problem = nil
        defer { isDeleting = false }
        let userId = await client.claims?.userId
        do {
            try await client.deleteAccount(password: password)
        } catch is OptiCloudClient.WrongPassword {
            problem = String(localized: "The password is not correct.")
            return
        } catch {
            problem = SignInError.from(error).message
            return
        }
        password = ""
        // The session and the device are gone: stop, forget the device with its queue and managed settings,
        // and the notes of this user that were not sent. The user's own settings stay.
        service.setTransmitting(false)
        service.disconnect()
        app.forgetDevice()
        if let userId { await journal.removeNotes(ofUser: userId) }
        app.signOut()
        // The tabs go away with the device; the start of the app shows the note.
        app.accountWasDeleted = true
    }
}
