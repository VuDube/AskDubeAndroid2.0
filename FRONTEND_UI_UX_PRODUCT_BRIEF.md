# ASKDUBE
 
# ULTIMATE MASTER FRONTEND UI/UX PRODUCT BRIEF
 
## Complete Native Android Application — Visual Identity, User Experience, Screens, Navigation, Interactions and Design-System Specification
 
**Document:** `ASKDUBE_FRONTEND_AskDube_PRODUCT_BRIEF.md`
**Product:** AskDube
**Document type:** Complete frontend UI/UX product specification
**Platform:** Native Android
**Primary language:** Kotlin
**UI framework:** Jetpack Compose
**Design system:** Material 3, customised for AskDube
**Jurisdictional focus:** Republic of South Africa
**Primary target device:** Xiaomi Redmi 15C 4G
**Target hardware:** 4 GB physical RAM, MediaTek Helio G81-Ultra, ARM64
**Primary user experience:** Professional legal intelligence and litigation workspace
**Design direction:** Premium, modern, restrained, sophisticated, accessible, mobile-first and adaptive
**Product architecture:** Local-first, privacy-first, offline-first
**Companion engineering authority:** `AGENTS.md`
**Companion product and technical authority:** `AskDube_PRODUCT_BRIEF.md`
**Status:** Definitive frontend implementation specification, subject to the explicit verification and approval gates contained herein.
 
***
 
# 1. PURPOSE AND AUTHORITY OF THIS DOCUMENT
 
## 1.1 Purpose
 
This document defines the complete frontend user interface and user experience of AskDube.
 
It is intended to be consumed directly by an advanced AI coding agent, Android development team, UI/UX engineer or product implementation team.
 
It specifies what must be designed, implemented, connected, displayed, validated and tested throughout the application.
 
It is not a conceptual design proposal, a high-level wireframe description or a collection of optional visual suggestions.
 
It is the controlling frontend implementation specification.
 
The final application must provide a coherent, fully functional user experience covering:
 
- Application branding and visual identity.
- Native splash screen.
- Onboarding and first-run configuration.
- Authentication and device security.
- Primary and secondary navigation.
- Home dashboard.
- AI chat and legal intelligence workspace.
- Matter management.
- Document library.
- Document import and ingestion.
- Cloud storage connections.
- Legal research.
- Forensic investigation.
- Chronology and evidence management.
- Legal drafting and document studio.
- Workflows and skills.
- Reports and presentations.
- Settings and security.
- All relevant dialogs, sheets, popups, menus, overlays and confirmations.
- Buttons, toggles, selectors, text inputs and other controls.
- Loading, progress, success, warning, empty, offline and error states.
- Accessibility.
- Adaptive layouts.
- Motion, transitions and feedback.
- Functional navigation and persistence.
- Frontend testing and acceptance criteria.

 
Every screen must be designed as part of the same application, with consistent navigation, shared components, common design tokens and predictable interactions.
 
## 1.2 Document hierarchy
 
The three controlling documents have distinct responsibilities:
 

|Document|Authority|
|---|---|
|Original `AskDube_PRODUCT_BRIEF.md`|Overall product requirements, legal capabilities, architecture, integrations, data and AI requirements|
|`AGENTS.md`|Engineering execution, security, implementation discipline, architecture and quality gates|
|This frontend product brief|Complete visual, interaction, navigation and frontend implementation requirements|
 
This document supplements and operationalises the original product brief and `AGENTS.md`.
 
It does not replace their requirements.
 
Where a frontend interaction touches authentication, encryption, inference, legal research, document storage or another backend capability, the implementation must comply with the corresponding security and architecture requirements in those documents.
 
## 1.3 Absolute frontend requirements
 
The implementation must:
 
1. Be a genuine native Android application.
2. Use Kotlin and Jetpack Compose.
3. Use Material 3 components and design principles.
4. Preserve the established AskDube navy-and-gold identity.
5. Implement the five-destination mobile navigation.
6. Implement the specified navy-and-gold splash screen.
7. Provide a complete and functional screen inventory.
8. Provide real interactions rather than decorative controls.
9. Reflect actual backend and device states.
10. Protect confidential legal information.
11. Support the target handset's constrained memory and display environment.
12. Adapt to larger Android windows without compromising the mobile experience.
13. Provide accessible controls and screen-reader semantics.
14. Preserve user work across navigation and application process recreation.
15. Avoid unnecessary visual complexity, excessive animation and resource-intensive effects.

 
A screen is not complete simply because its visual layout exists. Its controls, navigation, state, persistence, error handling and required business operations must also function.
 
***
 
# 2. PRODUCT IDENTITY AND USER EXPERIENCE
 
## 2.1 Product definition
 
AskDube is a privacy-conscious, local-first legal intelligence and litigation-support application designed primarily for South African criminal and civil litigation.
 
It provides a unified professional workspace through which an authorised user can:
 
- Interact with the AskDube legal assistant.
- Conduct legal research.
- Analyse legislation and judgments.
- Manage legal matters.
- Import and organise documents.
- Search matter-specific evidence.
- Conduct forensic document audits.
- Build chronologies.
- Identify contradictions and evidential gaps.
- Analyse parties, communications and obligations.
- Reconcile financial information.
- Prepare legal drafts.
- Generate reports and supporting documents.
- Connect approved document-storage providers.
- Manage local AI and online research settings.

 
The frontend must communicate that AskDube is a serious legal productivity environment, not a generic chatbot with a legal-themed skin.
 
## 2.2 Target users
 
The primary experience is designed for:
 
- Advocates.
- Attorneys.
- Legal practitioners.
- Litigation professionals.
- Legal researchers.
- Authorised legal support personnel.

 
The interface must remain understandable to a user who is not technically sophisticated.
 
Advanced capabilities must be available without forcing the user to understand AI infrastructure, vector databases, OAuth, cryptographic key management or model internals.
 
Use plain language for user-facing explanations.
 
Technical information should be available in appropriate advanced settings and diagnostic views.
 
## 2.3 Experience principles
 
The entire application must follow these principles.
 
**Professionalism**
 
The visual language must be appropriate for legal practice: restrained, polished and credible.
 
**Clarity**
 
The user must understand what screen they are viewing, which matter is active, what source material is being used and what action will occur.
 
**Progressive disclosure**
 
Show essential controls first. Advanced options should be available when required rather than overwhelming every screen.
 
**Trust**
 
Never use a visual indicator to imply a security, legal verification or AI capability that is not actually active.
 
**Efficiency**
 
Common actions must be accessible with minimal navigation.
 
**Continuity**
 
The application must preserve navigation state, drafts, workflow progress and document context.
 
**Accessibility**
 
All core tasks must be achievable using supported accessibility features, not only visual gestures.
 
**Privacy**
 
Confidentiality status, storage destination, AI execution mode and external-sharing implications must be clear at relevant decision points.
 
***
 
# 3. BRAND IDENTITY AND VISUAL DESIGN SYSTEM
 
## 3.1 Brand personality
 
AskDube must have a distinctive legal-technology identity.
 
The brand should communicate:
 
- Authority.
- Intelligence.
- Precision.
- Confidentiality.
- Professional integrity.
- Reliability.
- Modernity.
- Sophistication.
- Clarity.

 
Avoid:
 
- Cartoon-style AI characters.
- Generic robot illustrations.
- Excessive gradients.
- Neon colours.
- Excessive glassmorphism.
- Gaming-inspired effects.
- Unnecessary decorative animations.
- Excessive gold decoration.
- Generic consumer-chatbot styling.

 
The product must feel like a premium legal workspace.
 
## 3.2 Official brand colours
 
The following colours are the fixed starting brand palette inherited from the established AskDube product specification.
 

|Token|Colour|Hex|Purpose|
|---|---|---|---|
|Primary Navy|Deep Navy|`#0A2351`|Primary brand colour, app bars, selected navigation, key brand surfaces|
|Secondary Navy|Royal Navy|`#1A366A`|Secondary brand surfaces, gradients where appropriate, interactive emphasis|
|Warm Gold|Gold|`#B89B65`|Brand accent, selected highlights, decorative logo details and restrained emphasis|
|White|White|`#FFFFFF`|Main light surfaces and contrast|
|Primary Text|Charcoal|`#212121`|Main text on light backgrounds|
|Secondary Text|Slate Grey|`#626B78`|Supporting text|
|Background|Soft Neutral|`#F5F6F8`|Main light-theme background|
|Surface|White|`#FFFFFF`|Cards, sheets and content surfaces|
|Elevated Surface|Pale Neutral|`#ECEFF3`|Secondary containers|
|Border|Neutral Grey|`#DDE2E8`|Dividers and outlines|
 
The exact neutral values may be refined during implementation, provided the fixed brand colours remain unchanged and accessibility is maintained.
 
## 3.3 Semantic colours
 
Semantic colours must be distinguishable from the brand palette.
 

|State|Intended use|
|---|---|
|Success|Completed import, successful save, verified operation|
|Warning|Expiring credentials, low storage, incomplete verification|
|Error|Failed operation, integrity failure, invalid input|
|Information|Explanatory notices and neutral status|
|Disabled|Inactive or unavailable controls|
 
Do not use gold to mean success, red to mean ordinary information or colour alone to communicate status.
 
Every status must include an icon, text label or other non-colour indicator.
 
## 3.4 Colour application
 
Recommended distribution:
 
- Primary Navy: main brand identity and key navigation.
- Secondary Navy: secondary hierarchy and selected interactive states.
- Warm Gold: restrained highlights and brand details.
- White: primary content surfaces.
- Soft Neutral: application background.
- Charcoal: readable content.

 
Gold must not be used as small body text on white where the contrast is insufficient.
 
Use an appropriate darker accessible gold variant for text or interactive controls when required.
 
Do not change the official logo colours merely to satisfy a decorative design preference. Instead, adjust the surrounding surface or use an approved contrast variant.
 
## 3.5 Typography
 
Use a modern, highly legible sans-serif typeface.
 
Preferred approach:
 
- Inter where licensing, distribution and Android integration are appropriate.
- Otherwise use a suitable native Android system sans-serif.

 
Use a consistent typographic hierarchy.
 

|Text role|Recommended size|
|---|---:|
|Large screen title|28–32 sp|
|Screen title|24–28 sp|
|Section heading|18–22 sp|
|Card title|16–18 sp|
|Body|14–16 sp|
|Secondary body|13–14 sp|
|Caption|12–13 sp|
|Supporting metadata|12–13 sp|
|Button label|14–16 sp|
 
These are design starting points, not permission to force fixed text sizes when system font scaling is enabled.
 
Use:
 
- Clear heading weights.
- Readable line spacing.
- Consistent text alignment.
- Appropriate paragraph spacing.
- Strong distinction between headings and body content.

 
Legal document previews may use a document-appropriate typeface where needed.
 
## 3.6 Spacing system
 
Use a consistent 4 dp-based spacing system.
 

|Token|Value|
|---|---:|
|XS|4 dp|
|S|8 dp|
|M|12 dp|
|L|16 dp|
|XL|24 dp|
|XXL|32 dp|
|XXXL|48 dp|
|Section spacing|24–32 dp|
 
Avoid inconsistent one-off spacing values.
 
## 3.7 Shape and elevation
 
Recommended shape system:
 

|Component|Radius|
|---|---:|
|Small controls|8 dp|
|Standard cards|12 dp|
|Large cards|16 dp|
|Bottom sheets|24 dp top corners|
|Dialogs|20 dp|
|Large panels|16–20 dp|
|Chips|Fully rounded|
 
Use subtle elevation.
 
Avoid stacking multiple shadows, heavy outlines and gradients.
 
## 3.8 Iconography
 
Use a consistent modern icon set.
 
Preferred:
 
- Material Symbols.
- Material Icons.
- A consistent licensed vector icon library.

 
Icons must be:
 
- Visually consistent.
- Recognisable.
- Appropriate to their action.
- Accessible to screen readers.
- Used consistently throughout the application.

 
Do not use emoji as substitutes for core navigation or professional application icons.
 
Decorative icons must be hidden from accessibility services when they convey no additional information.
 
***
 
# 4. LOGO AND BRAND ASSET SPECIFICATION
 
## 4.1 Logo concept
 
Develop a distinctive AskDube logo and wordmark.
 
The visual identity must communicate the intersection of:
 
- Legal authority.
- Intelligent analysis.
- Precision.
- Professional technology.

 
The recommended design direction is a refined geometric legal emblem combined with a clear AskDube wordmark.
 
A restrained abstract legal reference may be used, such as a geometric shield, balanced scales motif or carefully integrated legal-column form.
 
Avoid an overly literal or cluttered combination of scales, gavels, courthouse columns, books and robot imagery.
 
The final logo must be visually distinctive at small sizes.
 
## 4.2 Logo variants
 
Produce:
 
1. Primary horizontal logo.
2. Vertical/stacked logo.
3. Standalone emblem.
4. Light-background variant.
5. Dark-background variant.
6. Monochrome variant.
7. Android launcher icon.
8. Adaptive foreground icon.
9. Splash-screen icon.
10. Small application icon.
11. Wordmark-only variant.

 
## 4.3 Logo colour rules
 
Primary variant:
 
- Navy emblem or wordmark.
- Warm gold secondary detail.
- White or transparent background as appropriate.

 
Dark variant:
 
- White wordmark.
- Gold emblem detail.
- Navy or transparent background.

 
Never use a logo variant that loses essential details at launcher-icon scale.
 
## 4.4 Logo assets
 
Required asset formats:
 
- SVG master.
- Android Vector Drawable where appropriate.
- High-resolution PNG exports.
- Adaptive launcher foreground/background assets.
- Splash-screen artwork compatible with Android requirements.

 
Keep source artwork in the repository.
 
Do not use a low-resolution raster logo as the only source of truth.
 
## 4.5 Logo placement
 
Use the primary logo in:
 
- Splash screen.
- Onboarding welcome screen.
- About screen.
- Appropriate empty states.
- Authentication or local-unlock branding where suitable.

 
Use the standalone emblem for:
 
- Launcher icon.
- Compact application identity.
- Small loading contexts.

 
Do not place a large logo on every operational screen.
 
***
 
# 5. EXACT SPLASH SCREEN SPECIFICATION
 
## 5.1 Mandatory visual design
 
The AskDube splash screen must use the following exact established design direction:
  
- Full-screen deep navy background: `#0A2351`.
- AskDube logo positioned centrally.
- The logo must be crisp, correctly proportioned and visually balanced.
- Use warm gold `#B89B65` for the short progress animation.
- The animation must be subtle, elegant and restrained.
- The overall experience must communicate professional legal technology.
- The splash must automatically transition into the application.
- There must be no mandatory Enter button.
- There must be no unnecessary onboarding or promotional text on the splash.
- There must be no distracting particles, sound effects, rotating 3D objects or elaborate animation.

 
The splash must not become a separate simulated loading application.
 
## 5.2 Composition
 
Use a centred composition.
 
The logo/emblem should be the primary focal point.
 
The progress animation should be placed beneath the logo with comfortable visual spacing.
 
The logo must remain proportionate on different screen dimensions.
 
Respect system display cutouts and safe areas.
 
The background must remain the fixed primary navy.
 
## 5.3 Progress animation
 
Use a short gold progress animation.
 
Preferred treatment:
 
- A thin gold line, arc or restrained progress indicator.
- Smooth movement.
- No flashing.
- No strobing.
- No excessive visual activity.
- No false percentage completion.

 
Do not display a percentage unless the application has a measurable startup operation whose progress is actually known.
 
The animation is a visual launch cue, not a claim that the AI model is loading.
 
## 5.4 Timing and dismissal
 
Target:
 
- A short, polished branded launch.
- Automatic transition into the application shell.
- Aim for dismissal and first usable shell within three seconds on the reference handset under defined test conditions.

 
This is a performance target, not a universal guarantee.
 
The splash must not wait for:
 
- AI model downloads.
- Model initialisation.
- Full document indexing.
- OCR.
- Cloud authentication.
- Cloud storage synchronisation.
- Online legal research.
- Background job completion.

 
These operations must occur after the application shell becomes available.
 
## 5.5 Native implementation
 
Use Android's supported SplashScreen API and compatibility library where required.
 
The branded starting theme must use the official navy background and approved launcher/splash artwork.
 
A short exit transition may be implemented using a supported Android splash exit callback.
 
Do not create a second full-screen Compose splash that unnecessarily duplicates the system splash.
 
The system splash must transition into the branded native application shell cleanly.
 
## 5.6 First launch and returning launch
 
First launch:
 
1. Show the native branded splash.
2. Initialise the minimum required application state.
3. Display the welcome/onboarding experience when appropriate.

 
Returning launch:
 
1. Show the native branded splash.
2. Restore the last safe application state.
3. Invoke local unlock if configured and required.
4. Open the last valid destination.

 
Never force a returning user through onboarding again unless the onboarding version has materially changed and requires renewed consent or configuration.
 
***
 
# 6. APPLICATION NAVIGATION ARCHITECTURE
 
## 6.1 Primary mobile navigation
 
The mobile application must use the established five-destination bottom navigation.
  
1. **Home**
2. **Chat**
3. **Matters**
4. **Library**
5. **More**

 
These five destinations are fixed.
 
Do not replace them with an unrelated navigation structure.
 
## 6.2 Navigation appearance
 
The bottom navigation must:
 
- Use a clean Material 3 navigation component.
- Have a restrained navy identity.
- Display a clear icon and label for each destination.
- Highlight the selected destination.
- Provide adequate touch targets.
- Respect system navigation and gesture areas.
- Avoid excessive visual decoration.
- Remain available on the main top-level application screens.

 
The selected destination must be visually obvious without relying on colour alone.
 
## 6.3 Navigation behaviour
 
- Tapping a destination opens its corresponding top-level screen.
- The application must preserve appropriate destination state when moving between top-level areas.
- Navigating away from a screen must not discard an unsaved draft.
- Back navigation must behave consistently.
- The Android system Back action must be supported.
- Nested screens must provide clear back navigation.
- Deep links must open the correct destination when implemented.
- Repeatedly tapping the selected destination must not create duplicate navigation stacks.

 
## 6.4 More navigation
 
The More destination opens a structured secondary navigation screen.
 
Required destinations:
 
- Legal Research.
- Forensic Investigation.
- Workflows.
- Drafts.
- Reports.
- Cloud Connections.
- Model Management.
- Skills and Prompts.
- Security.
- Settings.
- Help and Support.
- About AskDube.

 
Use grouped navigation sections.
 
Suggested groups:
 
**Legal Workspace**
 
- Research.
- Forensic Audit.
- Workflows.
- Drafts.
- Reports.

 
**Resources**
 
- Documents and Storage Connections.
- AI Model.
- Skills and Instructions.

 
**Application**
 
- Security and Privacy.
- Settings.
- Help.
- About.

 
Do not bury frequently used primary tasks in the More screen.
 
## 6.5 Navigation drawer and menus
 
Use contextual menus and a navigation drawer only where they improve navigation.
 
The More screen is the primary secondary navigation destination.
 
A global overflow menu may provide:
 
- Help.
- Feedback.
- About.
- Diagnostics.

 
Do not create multiple competing navigation systems.
 
## 6.6 Adaptive navigation
 
Use Android window size classes rather than device-name detection or fixed assumptions about physical screen size.
 
Recommended behaviour:
 

|Available window width|Layout|
|---|---|
|Compact, below 600 dp|Bottom navigation|
|Medium, 600–839 dp|Navigation rail or suitable adaptive navigation|
|Expanded, 840–1199 dp|Navigation rail and multi-pane layouts|
|Large, 1200–1599 dp|Expanded workspace|
|Extra-large, 1600 dp and above|Wider multi-pane workspace|
 
The application must adapt dynamically when the window is resized, rotated, folded or placed in split-screen mode.
 
For expanded layouts, use appropriate list-detail and supporting-pane patterns.
 
Do not assume that every tablet or desktop-sized Android window has the same layout.
 
***
 
# 7. COMPLETE SCREEN INVENTORY
 
The following screens constitute the required frontend scope.
 
# 7A. LAUNCH, ONBOARDING AND FIRST-RUN EXPERIENCE
 
## 7A.1 Splash screen
 
As specified in Section 5.
 
## 7A.2 Welcome screen
 
Purpose: introduce AskDube and explain the core product.
 
Elements:
 
- AskDube logo.
- Welcome heading.
- Short product description.
- Professional legal-workspace visual.
- Privacy-first explanation.
- Primary action: `Get Started`.
- Secondary action: `Learn About Privacy`.

 
Do not overload the welcome screen with technical detail.
 
## 7A.3 Privacy and data-handling introduction
 
Explain in plain language:
 
- Confidential matter documents are intended to remain on-device for AI inference.
- Local AI and online legal research are separate operations.
- Online research may transmit a minimised search query to an approved provider.
- Cloud storage is optional and separately configured.
- Users control document import and sharing.
- AI-generated legal work requires professional verification.

 
Provide:
 
- `Continue`.
- `View Privacy Details`.
- `Back`.

 
Do not describe encryption as active until it has been configured and verified.
 
## 7A.4 Device compatibility screen
 
Show:
 
- Device information.
- Android version.
- Physical memory information where reliably available.
- Available storage.
- ARM64 compatibility.
- Local model compatibility status.
- Required permissions, if any.
- Warnings where a capability is unavailable.

 
Do not expose unnecessary low-level technical information to ordinary users.
 
Use expandable `Technical Details`.
 
## 7A.5 Local security setup
 
Provide:
 
- Enable biometric unlock.
- Device credential fallback.
- Local application lock.
- Lock timeout selector.
- Explanation of local protection.
- Recovery information.

 
Controls:
 
- Biometric switch.
- Timeout selector.
- `Continue`.
- `Skip for Now` only if the security policy permits it.

 
Do not represent a biometric screen lock as account authentication.
 
## 7A.6 Passkey setup
 
Only display account-based passkey registration when the relying-party backend is configured.
 
Provide:
 
- Explanation of passkeys.
- `Create Passkey`.
- `Not Now`.
- Success and failure states.
- Credential Manager interaction.

 
Do not simulate a passkey registration flow when no backend exists.
 
## 7A.7 Recovery setup
 
Explain:
 
- Why recovery matters.
- What happens if the device is lost.
- Which data can be recovered.
- Which keys or content may become inaccessible.
- What the recovery method protects.

 
Controls:
 
- Configure recovery.
- Confirm recovery.
- Continue.
- Back.

 
Never display a recovery-complete status without a verified recovery configuration.
 
## 7A.8 AI model setup
 
Show:
 
- Model name: Qwen3-0.6B.
- Runtime: verified selected runtime.
- Model version.
- Quantisation.
- Approximate download size.
- Licence.
- Storage requirement.
- Download status.
- Integrity verification status.
- Installation status.

 
Controls:
 
- Download.
- Pause.
- Resume.
- Cancel.
- Retry.
- Verify.
- Remove model.

 
The model must not download automatically without an appropriate user-authorised setup action.
 
If the exact model artefact has not been validated, show `Model configuration unavailable` rather than displaying an invented version.
 
## 7A.9 Onboarding completion
 
Show:
 
- AskDube logo.
- Setup summary.
- Model readiness.
- Local security readiness.
- Storage readiness.
- Primary action: `Open AskDube`.

 
Allow the user to enter the application shell even if optional cloud integrations remain unconfigured.
 
***
 
# 7B. HOME DASHBOARD
 
## 7B.1 Purpose
 
The Home screen is the user's central operational dashboard.
 
It must provide immediate access to common tasks and a concise overview of active legal work.
 
## 7B.2 Header
 
Include:
 
- AskDube emblem or compact wordmark.
- Greeting.
- User profile/avatar control.
- Notifications or activity indicator.
- Optional global search control.

 
Avoid a large decorative header that consumes the limited screen area.
 
## 7B.3 Current matter context
 
Where a matter is selected, display:
 
- Matter name.
- Matter reference.
- Matter status.
- Last activity.
- Quick link to open the matter.

 
Provide a clear option to change the active matter.
 
Never silently change matter context.
 
## 7B.4 Quick action cards
 
Required actions:
 
1. New Chat.
2. New Matter.
3. Import Documents.
4. Research Law.
5. Forensic Audit.
6. Draft Document.

 
Use clear icons, concise labels and accessible touch areas.
 
The layout must adapt to available width.
 
## 7B.5 Recent matters
 
Display:
 
- Matter name.
- Reference.
- Type.
- Status.
- Last activity.
- Optional progress indicator where backed by real workflow state.

 
Actions:
 
- Open.
- More options.

 
More options may include archive, rename or other authorised operations.
 
## 7B.6 Recent documents
 
Display:
 
- Filename.
- File type.
- Matter association.
- Storage source.
- Last modified date.
- Indexing state.

 
Actions:
 
- Open.
- Preview.
- More options.

 
## 7B.7 Pending actions and approvals
 
Display genuine pending tasks:
 
- Draft awaiting approval.
- High-risk action awaiting confirmation.
- Import requiring attention.
- Conflict requiring resolution.
- Failed verification.
- Outstanding workflow checkpoint.

 
Do not create fabricated pending items.
 
## 7B.8 Background jobs
 
Show actual running or queued operations:
 
- Document import.
- OCR.
- Extraction.
- Indexing.
- Cloud upload.
- Cloud download.
- Synchronisation.
- Report generation.
- Export.

 
Each job should display:
 
- Task name.
- Matter/document where relevant.
- Status.
- Progress if measurable.
- Last update.
- Cancel or open details.

 
## 7B.9 System status
 
Include compact indicators for:
 
- Local model installed/available.
- Model loaded/unloaded.
- Local inference status.
- Internet availability.
- Online research availability.
- Storage health.
- Sync state.

 
Do not use a single ambiguous `AI Active` indicator.
 
## 7B.10 Home empty state
 
When no matters or documents exist:
 
- Explain how to start.
- Offer `Create Matter`.
- Offer `Start Chat`.
- Offer `Import Documents`.

 
Use a restrained brand illustration or logo emblem.
 
***
 
# 7C. GLOBAL SEARCH
 
## 7C.1 Search entry
 
Global search must be accessible from the application shell.
 
Search categories:
 
- Matters.
- Documents.
- Conversations.
- Drafts.
- Authorities.
- Research results.
- Evidence.
- Chronology events.

 
## 7C.2 Search interface
 
Elements:
 
- Search input.
- Clear control.
- Search history.
- Category filters.
- Matter filter.
- Date filter.
- File type filter.
- Search results.
- Empty state.

 
## 7C.3 Search behaviour
 
- Search local indexed content by default.
- Respect matter boundaries.
- Clearly identify remote search when invoked.
- Preserve source metadata.
- Highlight matching terms where appropriate.
- Do not send confidential text to online search providers.

 
## 7C.4 Search results
 
Each result should show:
 
- Result title.
- Type.
- Matter.
- Source/provider.
- Matching passage or metadata.
- Date.
- Relevance context.

 
Selecting a result opens its appropriate detail view.
 
***
 
# 7D. AI CHAT WORKSPACE
 
## 7D.1 Purpose
 
The Chat destination is the central AskDube conversational interface.
 
It must support legal research, forensic investigation, legal drafting and general matter analysis.
 
## 7D.2 Chat screen layout
 
The screen must contain:
 
1. Top app bar.
2. Conversation title.
3. Current matter selector.
4. Operating-mode selector.
5. Source-context controls.
6. Conversation message area.
7. Composer.
8. Attachment/import control.
9. Send/stop control.
10. Optional conversation actions.

 
## 7D.3 Chat header
 
Display:
 
- Conversation title.
- Active matter.
- Mode.
- More menu.

 
More menu:
 
- Rename.
- Save to matter.
- Export.
- Clear conversation, subject to confirmation.
- Delete conversation, subject to confirmation.

 
## 7D.4 Operating modes
 
Provide these four established modes:
 
**Legal Research**
 
For legal questions, legislation, judgments, legal principles and current legal-source research.
 
**Forensic Investigation**
 
For structured document audits, chronology, evidence analysis, contradictions and financial reconciliation.
 
**Legal Drafting**
 
For professional legal document drafting using approved instructions, sources and matter information.
 
**General Matter Analysis**
 
For general analysis of matter documents and issues.
 
Mode selection must be explicit.
 
The interface must explain the purpose of each mode.
 
Do not suggest that selecting a mode guarantees the model's legal accuracy.
 
## 7D.5 Matter selector
 
Display:
 
- Current matter.
- Matter search.
- Recent matters.
- Select matter.
- No-matter option.

 
Changing the matter must not silently mix previous matter context into the new matter.
 
## 7D.6 Source-context selector
 
Provide:
 
- Select documents.
- Select folders or collections where supported.
- Include/exclude source controls.
- Active source chips.
- Clear selection.
- View source list.

 
Show the number of selected sources.
 
The selected source scope must be visible before submitting a question.
 
## 7D.7 Message composer
 
Required controls:
 
- Multiline text field.
- Placeholder: `Ask AskDube...`
- Attach/import button.
- Optional voice/dictation button.
- Send button.
- Stop-generation button while generating.

 
The composer must:
 
- Expand for longer messages.
- Remain usable with the keyboard open.
- Avoid hiding the send button.
- Preserve text if generation is cancelled.
- Support paste.
- Support multiline input.
- Prevent accidental duplicate submissions.

 
Voice input is optional and must not be represented as implemented until a functioning, privacy-reviewed voice pipeline exists.
 
## 7D.8 User messages
 
Display:
 
- Message text.
- Timestamp where appropriate.
- Attachment references.
- Relevant matter/source context.

 
Provide an appropriate contextual action menu.
 
## 7D.9 Assistant messages
 
Support structured content sections:
 
- Summary.
- Facts.
- Applicable Law.
- Analysis.
- Conclusion.
- Limitations.
- Next Steps.

 
Not every answer must contain every section. The layout must adapt to the answer type.
 
Provide:
 
- Copy.
- Save.
- Export.
- Citation inspection.
- Regenerate where safe.
- Create follow-up task.

 
## 7D.10 Citations
 
Render citations as clear interactive chips or inline references.
 
Each citation must open a source detail view showing:
 
- Source title.
- Source type.
- Publisher.
- Retrieval date.
- Publication date where known.
- Relevant passage.
- Page/paragraph/section locator where available.
- Authority status.
- Currentness status.
- Source URL or original document reference.

 
Never display a citation as verified if it has not passed the application's verification process.
 
## 7D.11 Local/online indicators
 
The chat must clearly distinguish:
 
- Local AI generation.
- Online legal research.
- Retrieved local documents.
- Retrieved online sources.

 
Do not conflate local AI inference with internet access.
 
Display status text such as:
 
- `Local model ready`.
- `Generating on device`.
- `Online research not enabled`.
- `Searching approved legal sources`.
- `Offline — local sources only`.

 
## 7D.12 Streaming and interruption
 
While generating:
 
- Display a restrained activity indicator.
- Stream text where supported.
- Provide Stop.
- Preserve partial output if cancelled.
- Clearly label incomplete responses.
- Do not automatically submit a new request when the user edits a message.

 
## 7D.13 Chat empty state
 
Display:
 
- AskDube identity.
- Short explanation.
- Suggested prompts.

 
Suggested examples:
 
- `Analyse this legal issue.`
- `Summarise the selected judgment.`
- `Build a chronology from these documents.`
- `Identify contradictions in the evidence.`
- `Prepare a legal research memorandum.`

 
Suggested prompts must not imply that a source has already been loaded.
 
***
 
# 7E. MATTERS
 
## 7E.1 Matter list
 
The Matters destination must show:
 
- Matter search.
- Filter control.
- Sort control.
- New Matter action.
- Matter cards/list.

 
Filters:
 
- All.
- Active.
- Pending.
- Archived.
- Criminal.
- Civil.

 
Additional filters may include court, procedural stage and date.
 
## 7E.2 Matter card
 
Each matter card should display:
 
- Matter name.
- Reference.
- Matter type.
- Court/forum where available.
- Status.
- Last activity.
- Document count where accurate.
- Optional outstanding-action count.

 
Actions:
 
- Open.
- More options.

 
## 7E.3 New Matter sheet
 
Fields:
 
- Matter name.
- Matter reference.
- Matter type.
- Jurisdiction.
- Court/forum.
- Case number, if available.
- Procedural stage.
- Description.
- Confidentiality classification.
- Responsible practitioner or profile.

 
Matter type:
 
- Criminal.
- Civil.
- Other legal matter.

 
Actions:
 
- Create Matter.
- Cancel.

 
Validate mandatory fields.
 
Do not invent case numbers or party information.
 
## 7E.4 Matter detail
 
The Matter Detail screen must provide a clear overview and access to all matter workspaces.
 
Header:
 
- Matter name.
- Matter reference.
- Status.
- More menu.

 
Matter sections:
 
1. Overview.
2. Parties.
3. Instructions.
4. Documents.
5. Chronology.
6. Issues and Legal Elements.
7. Evidence.
8. Authorities.
9. Obligations and Deadlines.
10. Financials.
11. Contradictions and Gaps.
12. Drafts and Approvals.
13. Audit Log.

 
On compact phones, present these as a vertically navigable tab or section structure.
 
On expanded displays, use a list-detail or multi-pane layout where useful.
 
## 7E.5 Matter overview
 
Show:
 
- Matter description.
- Key parties.
- Court/forum.
- Procedural status.
- Key dates.
- Recent activity.
- Document inventory.
- Outstanding tasks.
- Recent research.
- Related drafts.

 
## 7E.6 Parties and relationships
 
Display party records and their known relationships.
 
Actions:
 
- Add party.
- Edit.
- View linked documents.
- View related events.

 
Do not infer relationships merely because two people appear in the same document.
 
## 7E.7 Instructions and scope
 
Display:
 
- Original instructions.
- Scope.
- Limitations.
- Outstanding questions.
- Changes to instructions.
- Relevant source attachments.

 
Preserve the distinction between instructions and established evidence.
 
## 7E.8 Matter archive and deletion
 
Archive and delete must be separate operations.
 
Archive:
 
- Remove from the active matter list.
- Preserve matter data.
- Allow restoration.

 
Delete:
 
- Require strong confirmation.
- Explain the impact on documents, indexes, local copies and cloud copies.
- Explain backup/retention limitations.
- Require reauthentication where policy requires.
- Never silently delete evidence or remote originals.

 
***
 
# 7F. UNIFIED DOCUMENT LIBRARY
 
## 7F.1 Purpose
 
The Library destination is the central document repository and source-management interface.
 
It must unify local documents, user-selected Android files and connected storage providers.
 
## 7F.2 Library header
 
Include:
 
- `Library` title.
- Search.
- Import action.
- More options.

 
## 7F.3 Library filters
 
Required categories:
 
- All Files.
- Recent.
- Pinned Offline.
- Cloud Only.
- Cached.
- Indexed.
- Failed.
- Conflicts.
- Archived.

 
Provide clear selected-filter feedback.
 
## 7F.4 Library search
 
Search by:
 
- Filename.
- Document content.
- Matter.
- Provider.
- File type.
- Date.
- Tag.

 
Filters must be combinable where technically appropriate.
 
## 7F.5 Document list items
 
Display:
 
- File icon/type.
- Filename.
- Matter.
- Source/provider.
- Last modified.
- Size where available.
- Indexing state.
- Offline/cached state.

 
Actions:
 
- Open.
- Preview.
- More options.

 
## 7F.6 Document contextual menu
 
Options:
 
- Open.
- Preview.
- View Metadata.
- Pin Offline.
- Remove Offline Pin.
- Re-index.
- View Versions.
- Compare Versions.
- Move.
- Copy.
- Verify Integrity.
- Delete Local Cache.
- Delete Remote Original, where supported and authorised.

 
Do not combine local-cache deletion and remote-original deletion into one ambiguous control.
 
## 7F.7 Document detail
 
Show:
 
- Document name.
- File type.
- Original source.
- Matter.
- Import date.
- Original file hash.
- Size.
- Version.
- Confidentiality class.
- Extraction status.
- OCR status.
- Indexing status.
- Storage status.
- Last verification.

 
Actions:
 
- Open.
- Preview.
- Pin Offline.
- Re-index.
- View History.
- Export.

 
## 7F.8 Version history
 
Display:
 
- Version number.
- Timestamp.
- Source.
- Hash.
- Provider version identifier where available.
- Status.

 
Provide:
 
- Compare.
- Open.
- Restore as a new version where supported.

 
Never overwrite an original legal evidence version without preserving the prior version.
 
## 7F.9 Document preview
 
Support a structured preview appropriate to the format.
 
PDF:
 
- Page navigation.
- Zoom.
- Search within document.
- Page thumbnails where resource limits permit.
- Text selection where supported.

 
DOCX:
 
- Headings.
- Paragraphs.
- Tables.
- Footnotes where supported.

 
XLSX:
 
- Sheet selector.
- Table/grid preview.
- Formula/value distinction where supported.

 
PPTX:
 
- Slide navigation.
- Slide preview.
- Speaker notes where supported.

 
Images:
 
- Zoom.
- Rotation where appropriate.
- OCR state.
- Original image metadata where available and authorised.

 
Do not claim faithful rendering of unsupported document features.
 
## 7F.10 Library empty state
 
Show:
 
- Explanation of the Library.
- Import Documents action.
- Connect Storage action.
- Start a Matter action.

 
***
 
# 7G. DOCUMENT IMPORT AND INGESTION
 
## 7G.1 Import source bottom sheet
 
Required sources:
 
- Device Files.
- Android Documents.
- Google Drive.
- OneDrive/SharePoint.
- Dropbox.
- S3-compatible Storage.
- Paste Text.
- Camera/Scan.

 
Only display a provider as connected when its authentication and connection state are valid.
 
## 7G.2 Import workflow
 
1. Select source.
2. Select file or files.
3. Validate access.
4. Show file information.
5. Select matter.
6. Select confidentiality classification.
7. Select storage destination.
8. Identify duplicates or versions.
9. Configure OCR where appropriate.
10. Preview extraction where available.
11. Confirm import.
12. Show import and indexing progress.

 
## 7G.3 Import configuration screen
 
Fields:
 
- Destination matter.
- Storage provider.
- Confidentiality class.
- Import options.
- OCR options.
- Indexing options.
- Offline pinning.

 
Actions:
 
- Import.
- Cancel.

 
## 7G.4 Import queue
 
Show per-file:
 
- Filename.
- File type.
- Progress.
- Current operation.
- Status.
- Error details where applicable.

 
Actions:
 
- Pause.
- Resume.
- Retry.
- Cancel.
- Open Details.

 
## 7G.5 Extraction review
 
Where extraction preview is supported, show:
 
- Original document.
- Extracted content.
- Detected structure.
- OCR-derived sections.
- Warnings.
- Unsupported elements.

 
Actions:
 
- Accept.
- Retry.
- Cancel.
- View Original.

 
Do not present extracted text as a perfect reproduction of the source.
 
***
 
# 7H. CLOUD CONNECTIONS AND STORAGE MANAGEMENT
 
## 7H.1 Storage connections screen
 
Provider cards:
 
- Google Drive.
- Microsoft OneDrive.
- SharePoint.
- Dropbox.
- Amazon S3.
- Cloudflare R2.
- Backblaze B2.
- Wasabi.
- MinIO/custom S3-compatible storage.

 
Each provider card must display:
 
- Provider logo or icon.
- Provider name.
- Connection status.
- Account identity where safe.
- Last successful sync.
- Available operations.
- Reauthentication status.

 
## 7H.2 Provider connection detail
 
Show:
 
- Provider.
- Connected account.
- Granted permissions/scopes.
- Connection status.
- Sync settings.
- Storage destination.
- Disconnect action.

 
## 7H.3 Connection actions
 
- Connect.
- Reconnect.
- Reauthenticate.
- Disconnect.
- View Permissions.
- Manage Storage Location.

 
OAuth flows must use the actual provider's authentication interface.
 
Do not imitate provider consent screens.
 
## 7H.4 S3 configuration dialog
 
Fields:
 
- Provider name.
- Endpoint.
- Region.
- Bucket.
- Access method.
- Credential configuration.

 
Sensitive credentials must be handled through secure configuration mechanisms.
 
Do not display stored secrets in readable text.
 
## 7H.5 Synchronisation settings
 
Controls:
 
- Enable sync.
- Wi-Fi only.
- Allow mobile data.
- Charging only.
- Sync selected matters.
- Sync selected folders.
- Conflict notifications.

 
Explain the consequences of each setting.
 
## 7H.6 Transfer queue
 
Display:
 
- Uploads.
- Downloads.
- Pending.
- In progress.
- Failed.
- Conflicts.
- Completed.

 
Each transfer must support appropriate pause, resume, retry and cancel actions.
 
## 7H.7 Provider limitations
 
If a provider does not support a specific feature, show that limitation.
 
Examples:
 
- Version history unavailable.
- Resumable upload unsupported.
- Shared-drive operation unsupported.
- Permission expired.
- Provider unavailable.

 
Do not display an action as available if the connected provider cannot perform it.
 
***
 
# 7I. LEGAL RESEARCH WORKSPACE
 
## 7I.1 Purpose
 
The Legal Research screen is the dedicated workspace for investigating legal issues and finding relevant South African legal authorities.
 
It must be separate from general AI chat.
 
## 7I.2 Research home
 
Elements:
 
- Research question field.
- Jurisdiction selector.
- Relevant date selector.
- Source-profile selector.
- Freshness filter.
- Search action.
- Recent research.
- Saved research.

 
## 7I.3 Jurisdiction
 
Default jurisdiction:
 
`South Africa`
 
The interface may allow other jurisdictions when required, but must identify foreign law clearly.
 
## 7I.4 Source profiles
 
Provide selectable source categories:
 
- Official Primary Sources.
- Courts.
- SAFLII.
- Official Government Publications.
- Secondary Commentary.

 
Do not treat all source categories as having equivalent legal authority.
 
## 7I.5 Date and currency controls
 
Allow the user to specify:
 
- Current law.
- Law as at a selected date.
- Historical legal position.
- Publication date range.

 
Where currentness cannot be established, display the limitation.
 
## 7I.6 Privacy preview
 
Before sending an online research query, display:
 
- Search query.
- Search provider.
- Whether identifying information was detected.
- Whether the query has been minimised.
- Confirmation action.

 
Do not upload confidential documents.
 
## 7I.7 Research results
 
Each result displays:
 
- Title.
- Publisher.
- Source type.
- Publication date.
- Retrieval date.
- Verification status.
- Authority status.

 
Actions:
 
- Open.
- Save to Matter.
- Add to Authority Register.
- Compare.
- View Source Details.

 
## 7I.8 Source reader
 
Provide:
 
- Source title.
- Publisher.
- Original URL.
- Source type.
- Relevant passage.
- Highlighting.
- Section/paragraph/page locator.
- Retrieval date.
- Currency status.

 
## 7I.9 Authority comparison
 
Support side-by-side or sequential comparison of selected authorities.
 
Display:
 
- Court.
- Date.
- Citation.
- Relevant proposition.
- Relevant paragraph.
- Authority status.
- Differences.
- Treatment status where verified.

 
Do not generate an authoritative hierarchy from an unverified search snippet.
 
## 7I.10 Saved research
 
Provide:
 
- Research history.
- Saved research.
- Matter association.
- Source links.
- Last verified date.
- Offline availability.

 
***
 
# 7J. FORENSIC INVESTIGATION WORKSPACE
 
## 7J.1 Purpose
 
This is a central product capability.
 
The Forensic Investigation workspace must provide a structured, professional environment for conducting multi-document legal audits.
 
## 7J.2 Investigation dashboard
 
Display:
 
- Matter.
- Audit name.
- Scope.
- Source count.
- Processing status.
- Completed stages.
- Outstanding tasks.
- Review status.

 
Actions:
 
- New Audit.
- Resume.
- View Results.
- Export Report.

 
## 7J.3 New audit wizard
 
Stages:
 
1. Select Matter.
2. Define Instructions.
3. Select Documents.
4. Define Audit Scope.
5. Configure Analysis.
6. Review Privacy and Source Scope.
7. Confirm and Start.

 
Show progress through the stages.
 
Allow the user to move backwards without losing entered information.
 
## 7J.4 Audit scope
 
Selectable modules:
 
- Source Inventory.
- Document-by-Document Analysis.
- Chronology.
- Party and Authority Map.
- Obligation Register.
- Admissions and Denials.
- Financial Reconciliation.
- Contradiction Analysis.
- Evidence-to-Issue Mapping.
- Legal Research.
- Findings and Report.

 
## 7J.5 Audit progress screen
 
Show each stage:
 
- Not started.
- Queued.
- Processing.
- Completed.
- Requires review.
- Failed.
- Skipped.

 
Display progress only where actual progress can be measured.
 
Provide:
 
- Pause.
- Resume.
- Cancel.
- View Details.

 
## 7J.6 Audit results
 
Provide a tabbed or sectioned result workspace:
 
1. Executive Summary.
2. Source Inventory.
3. Document Analysis.
4. Chronology.
5. Parties.
6. Authorities.
7. Obligations.
8. Admissions/Denials.
9. Financial Reconciliation.
10. Contradictions.
11. Evidence Matrix.
12. Outstanding Questions.
13. Legal Analysis.
14. Report.

 
## 7J.7 Contradiction matrix
 
Each issue should show:
 
- Issue identifier.
- Conflicting propositions.
- Source A.
- Source B.
- Exact locators.
- Date.
- Relevant party.
- Nature of inconsistency.
- Alternative explanation.
- Review status.

 
Do not automatically label a witness dishonest or unreliable.
 
## 7J.8 Evidence-to-issue mapping
 
Display:
 
- Legal issue.
- Element or proposition.
- Supporting evidence.
- Contradicting evidence.
- Missing evidence.
- Source references.
- Review status.

 
## 7J.9 Review and approval
 
Provide checkpoints for practitioner review.
 
Actions:
 
- Mark Reviewed.
- Add Comment.
- Request Further Analysis.
- Reject Finding.
- Approve Report Draft.

 
Approval must be recorded accurately.
 
***
 
# 7K. CHRONOLOGY WORKSPACE
 
## 7K.1 Chronology list
 
Display events chronologically.
 
Each event shows:
 
- Date.
- Event.
- Relevant party.
- Source.
- Verification status.

 
Provide:
 
- Search.
- Filter.
- Sort.
- Add Event.
- Export.

 
## 7K.2 Event detail
 
Show:
 
- Event description.
- Exact date or date range.
- Source document.
- Page/paragraph/section.
- Relevant party.
- Supporting passage.
- Conflicting evidence.
- Review notes.

 
## 7K.3 Add/edit event
 
Fields:
 
- Date.
- Approximate/exact date status.
- Event description.
- Party.
- Source.
- Locator.
- Notes.

 
Do not force an exact date when the source provides only an approximate date.
 
## 7K.4 Timeline view
 
Provide a visual chronological view.
 
Use a restrained timeline design.
 
Allow:
 
- Zoom by date range.
- Filter by party.
- Filter by source.
- Expand event.
- Open original document.

 
Do not use colour alone to distinguish event categories.
 
***
 
# 7L. EVIDENCE MANAGEMENT
 
## 7L.1 Evidence register
 
Display:
 
- Evidence ID.
- Description.
- Source.
- Matter.
- Relevant issue.
- Verification status.
- Review status.

 
## 7L.2 Evidence detail
 
Show:
 
- Original source.
- Hash.
- Version.
- Source location.
- Extracted passage.
- Supporting proposition.
- Contradicting proposition.
- Authenticity status.
- Completeness status.
- Notes.

 
## 7L.3 Evidence actions
 
- Open Original.
- View Source Passage.
- Add Note.
- Link to Issue.
- Link to Chronology Event.
- Mark Reviewed.
- Export Reference.

 
Never silently modify an original evidence document.
 
***
 
# 7M. PARTY, AUTHORITY AND OBLIGATION WORKSPACES
 
## 7M.1 Party map
 
Show:
 
- Party/entity name.
- Party type.
- Known role.
- Related documents.
- Known relationships.
- Source references.

 
Use a relationship diagram where the available data and screen space justify it.
 
Provide a list alternative for accessibility.
 
## 7M.2 Authority register
 
Display:
 
- Authority name.
- Court or publisher.
- Citation.
- Date.
- Legal proposition.
- Verification status.
- Matter association.

 
## 7M.3 Obligation register
 
Display:
 
- Obligation.
- Obligor.
- Beneficiary.
- Source.
- Due date.
- Status.
- Performance evidence.
- Dispute status.

 
Filters:
 
- Outstanding.
- Completed.
- Disputed.
- Overdue.
- Unverified.

 
Do not automatically label an obligation as breached without a supported analysis.
 
***
 
# 7N. FINANCIAL RECONCILIATION
 
## 7N.1 Financial dashboard
 
Display:
 
- Total amount identified.
- Amount paid.
- Outstanding amount.
- Unmatched entries.
- Disputed entries.
- Reconciliation status.

 
Only display totals derived from actual source entries and validated calculations.
 
## 7N.2 Financial register
 
Columns or cards:
 
- Date.
- Description.
- Source.
- Amount.
- Currency.
- Debit/credit classification.
- VAT treatment where applicable.
- Reconciliation status.

 
## 7N.3 Financial detail
 
Show:
 
- Original source.
- Original amount.
- Calculation.
- Related transaction.
- Discrepancy.
- Review status.

 
Use decimal-safe financial calculations.
 
## 7N.4 Financial controls
 
- Add Entry.
- Edit Entry.
- Match.
- Unmatch.
- Flag Discrepancy.
- Export Schedule.

 
Preserve original source data.
 
***
 
# 7O. DRAFTING AND DOCUMENT STUDIO
 
## 7O.1 Purpose
 
The Drafting workspace must enable professional legal documents to be created, edited, reviewed and exported.
 
It must not behave like a simple chat transcript exported as a document.
 
## 7O.2 Drafting home
 
Show:
 
- New Draft.
- Recent Drafts.
- Templates.
- Drafts Awaiting Review.
- Approved Drafts.
- Export History.

 
## 7O.3 Document type selector
 
Support appropriate document categories, including:
 
- Legal Opinion.
- Research Memorandum.
- Legal Letter.
- Notice.
- Affidavit Draft.
- Pleading Draft.
- Heads of Argument Draft.
- Chronology.
- Evidence Schedule.
- Forensic Audit Report.
- Contractual Document.
- Other Legal Document.

 
Template availability must be based on actual approved templates.
 
## 7O.4 Draft creation wizard
 
Capture:
 
- Document type.
- Matter.
- Court/forum.
- Division.
- Case number.
- Parties.
- Instructions.
- Relief sought.
- Source documents.
- Applicable authorities.
- Required sections.
- Missing information.

 
## 7O.5 Draft editor
 
Provide:
 
- Document title.
- Editable document body.
- Structured headings.
- Paragraph numbering where appropriate.
- Formatting toolbar.
- Citation/footnote controls.
- Section navigation.
- Find/replace.
- Undo/redo.
- Save status.
- Version history.

 
## 7O.6 Review panel
 
Display:
 
- Missing information.
- Unverified facts.
- Unverified legal propositions.
- Citation warnings.
- Cross-reference issues.
- Formatting warnings.
- Outstanding review items.

 
## 7O.7 Approval state
 
Draft status must be visible:
 
- Draft.
- In Review.
- Changes Requested.
- Approved.
- Superseded.

 
A draft must remain labelled `Draft — Not Approved` until an authorised approval action has been recorded.
 
## 7O.8 Export
 
Supported export options depend on implemented exporters.
 
Targets include:
 
- PDF.
- DOCX.
- Markdown.
- TXT.
- RTF.
- Other validated formats.

 
Before export, provide a preview and formatting options.
 
Never automatically send, file or serve a generated legal document.
 
***
 
# 7P. WORKFLOWS AND SKILLS
 
## 7P.1 Workflow catalogue
 
Provide cards for:
 
- Legal Research.
- Forensic Audit.
- Criminal Litigation Analysis.
- Civil Litigation Analysis.
- Chronology Builder.
- Evidence Mapping.
- Contradiction Analysis.
- Financial Reconciliation.
- Legal Drafting.
- Citation Verification.
- Document Review.

 
Each card should show:
 
- Name.
- Purpose.
- Required inputs.
- Expected output.
- Estimated task complexity where measured.

 
## 7P.2 Workflow execution
 
Display:
 
- Workflow name.
- Matter.
- Input sources.
- Current stage.
- Completed stages.
- Pending approval.
- Errors.
- Execution history.

 
Controls:
 
- Start.
- Pause.
- Resume.
- Cancel.
- Retry.
- View Output.

 
## 7P.3 Tool invocation log
 
Show a user-friendly operational summary.
 
Do not expose hidden chain-of-thought or private model reasoning.
 
Display:
 
- Task performed.
- Input sources.
- Tool category.
- Result.
- Verification outcome.
- Timestamp.

 
## 7P.4 Skills and prompts
 
Normal users may view approved skill descriptions and versions.
 
Administrative prompt editing must be restricted.
 
Display:
 
- Skill name.
- Purpose.
- Version.
- Status.
- Last updated.
- Compatibility.

 
Do not expose internal secrets or hidden system instructions.
 
***
 
# 7Q. REPORTS AND PRESENTATIONS
 
## 7Q.1 Reports home
 
Report types:
 
- Research Memorandum.
- Legal Opinion Draft.
- Forensic Audit Report.
- Chronology Report.
- Evidence Matrix.
- Financial Schedule.
- Authority Register.
- Matter Summary.

 
## 7Q.2 Report preview
 
Provide:
 
- Report title.
- Matter.
- Generated date.
- Sections.
- Sources.
- Verification warnings.
- Approval status.

 
## 7Q.3 Presentation generation
 
Where presentation generation is implemented, support:
 
- Presentation title.
- Matter.
- Source selection.
- Outline.
- Slide preview.
- Edit.
- Export.

 
Do not create presentations from unsupported or unverified claims without marking the relevant limitations.
 
## 7Q.4 Export history
 
Display:
 
- File.
- Format.
- Date.
- Source report.
- Export status.
- Integrity status.

 
***
 
# 7R. SETTINGS AND APPLICATION MANAGEMENT
 
## 7R.1 Settings home
 
Organise settings into categories:
 
1. Profile and Account.
2. Security and Privacy.
3. AI Model.
4. Online Research.
5. Storage and Sync.
6. Offline Settings.
7. Prompts and Skills.
8. Data and Retention.
9. Notifications.
10. Accessibility and Appearance.
11. Help and Diagnostics.
12. About AskDube.

 
## 7R.2 Profile and account
 
Show:
 
- Local profile.
- Account status, if configured.
- Passkey status.
- Connected account.
- Sign-out where applicable.

 
## 7R.3 Security settings
 
Controls:
 
- Biometric unlock.
- Device credential fallback.
- Lock timeout.
- Recovery configuration.
- Device/session revocation.
- Reauthentication policy.
- Security event history.

 
## 7R.4 Encryption status
 
Display verified states:
 
- Local encryption configured.
- Protected key available.
- Cloud client-side encryption enabled.
- Recovery configured.
- Key unavailable.
- Integrity verification failed.

 
Never use a generic green shield to claim all documents are encrypted.
 
## 7R.5 AI model management
 
Show:
 
- Model name.
- Runtime.
- Version.
- Quantisation.
- Installed state.
- Download size.
- Storage used.
- Model checksum verification.
- Memory status.
- Last loaded.
- Runtime errors.

 
Actions:
 
- Download.
- Load.
- Unload.
- Update.
- Verify.
- Remove.

 
Do not provide a user-selectable list of unsupported models.
 
## 7R.6 Online research settings
 
Show:
 
- Online research enabled/disabled.
- Provider.
- Provider connection status.
- Current budget or quota only when actual provider data is available.
- Search history settings.
- Query privacy controls.
- Matter-level restrictions.

 
## 7R.7 Offline settings
 
Provide:
 
- Offline mode.
- Local model availability.
- Offline-pinned documents.
- Local search availability.
- Pending sync queue.
- Last successful sync.

 
Offline mode must not be presented as disabling the entire application.
 
## 7R.8 Appearance and accessibility
 
Settings:
 
- Light theme.
- Dark theme.
- System default.
- Text scaling support.
- Reduced motion.
- High-contrast option where implemented.
- Haptic feedback.
- Screen-reader guidance.

 
## 7R.9 Data and retention
 
Provide:
 
- Local storage overview.
- Cache management.
- Export personal data.
- Delete selected conversations.
- Archive matter.
- Delete matter.
- Retention explanation.

 
Destructive operations require clear warnings and appropriate reauthentication.
 
***
 
# 7S. HELP, DIAGNOSTICS AND ABOUT
 
## 7S.1 Help centre
 
Provide clear help categories:
 
- Getting Started.
- Managing Matters.
- Importing Documents.
- Using AskDube Chat.
- Legal Research.
- Forensic Investigation.
- Drafting.
- Storage Connections.
- Offline Use.
- Security and Privacy.

 
## 7S.2 Diagnostics
 
Display non-sensitive technical information:
 
- Application version.
- Build number.
- Android version.
- Device compatibility.
- Model runtime status.
- Database health.
- Storage availability.
- Provider connectivity.
- Last error summary.

 
Do not expose secrets, tokens or confidential document contents.
 
## 7S.3 About
 
Show:
 
- AskDube logo.
- Application name.
- Version.
- Copyright.
- Licence information.
- Privacy policy.
- Terms.
- Open-source notices.
- Contact/support information where configured.

 
Do not invent legal or corporate ownership details.
 
***
 
# 8. COMPLETE MODAL, DIALOG, BOTTOM-SHEET AND OVERLAY INVENTORY
 
All overlays must follow the same design system.
 
Use the appropriate interaction pattern:
 
- Dialog for focused decisions.
- Bottom sheet for contextual actions and short workflows.
- Full-screen sheet for complex multi-step tasks.
- System interface for platform authentication and permissions.
- Snackbar for brief, non-blocking feedback.
- Banner for persistent state.
- Tooltip for brief contextual assistance.

 
Do not use a full-screen modal for every simple action.
 
## 8.1 Required dialogs and sheets
 

|ID|Component|Purpose|
|---|---|---|
|D01|Local Unlock|Biometric/device credential reauthentication|
|D02|Passkey|Native Credential Manager interaction|
|D03|Privacy Details|Explain data handling|
|D04|New Matter|Create matter|
|D05|Edit Matter|Edit matter metadata|
|D06|Matter Selector|Change active matter|
|D07|Mode Selector|Select chat mode|
|D08|Source Selector|Select documents and sources|
|D09|Import Source|Choose import provider|
|D10|Import Configuration|Configure matter, classification and destination|
|D11|File Preview|Preview imported document|
|D12|Extraction Review|Review extracted content|
|D13|Citation Details|Inspect source and pinpoint|
|D14|Research Privacy Confirmation|Approve minimised online query|
|D15|Provider Connection|Start OAuth/provider connection|
|D16|OAuth Scope Explanation|Explain requested access|
|D17|S3 Configuration|Configure S3-compatible storage|
|D18|Storage Destination|Select folder/bucket/drive|
|D19|Disconnect Provider|Confirm provider disconnection|
|D20|Delete Local Cache|Remove local copy|
|D21|Delete Remote Original|Confirm remote deletion|
|D22|Version Conflict|Resolve document conflict|
|D23|Version Comparison|Compare versions|
|D24|Export Settings|Configure export|
|D25|Draft Approval|Record review/approval|
|D26|High-Risk Action|Confirm external or destructive operation|
|D27|Model Download|Confirm model installation|
|D28|Model Update|Update model|
|D29|Model Removal|Remove local model|
|D30|Low Storage Warning|Explain insufficient storage|
|D31|Low Memory Notice|Explain paused operation|
|D32|Offline Notice|Explain unavailable online operation|
|D33|Provider Rate Limit|Explain provider restriction|
|D34|Extraction Failure|Show parser/OCR failure details|
|D35|Permission Rationale|Explain required platform permission|
|D36|Session Timeout|Explain local lock/session expiry|
|D37|Error Recovery|Provide safe retry/recovery actions|
|D38|Archive Matter|Confirm archive|
|D39|Delete Matter|Confirm matter deletion|
|D40|Delete Conversation|Confirm conversation deletion|
|D41|Rename Conversation|Rename conversation|
|D42|Create Chronology Event|Add event|
|D43|Add Evidence|Add evidence record|
|D44|Add Obligation|Add obligation|
|D45|Financial Entry|Add/edit financial entry|
|D46|Add Party|Add/edit party|
|D47|Add Note|Add note to a matter or item|
|D48|Workflow Approval|Approve workflow stage|
|D49|Cancel Running Task|Confirm cancellation where work may be lost|
|D50|Notification Details|Explain an application notification|
 
## 8.2 Dialog layout
 
A standard dialog should contain:
 
- Clear title.
- Concise explanation.
- Relevant details.
- Optional fields.
- Primary action.
- Secondary action.
- Accessible close control where appropriate.

 
Do not place multiple destructive actions beside one another without clear separation.
 
## 8.3 Destructive actions
 
Use explicit action labels.
 
Prefer:
 
- `Delete Local Copy`
- `Delete Remote File`
- `Delete Matter`
- `Archive Matter`
- `Remove Model`

 
Avoid ambiguous labels such as `Remove` where the effect is unclear.
 
Do not make destructive actions the default focused action.
 
Require stronger confirmation for irreversible or high-impact actions.
 
## 8.4 Bottom sheets
 
Use bottom sheets for:
 
- Import source selection.
- Matter selection.
- Mode selection.
- Source selection.
- Document actions.
- Citation details.
- Filters.
- Sort options.
- Quick creation actions.

 
For complex multi-stage workflows, use a full-screen sheet or dedicated screen.
 
## 8.5 Popup menus
 
Context menus must be:
 
- Relevant to the selected item.
- Short.
- Ordered by frequency and importance.
- Clearly labelled.
- Accessible.
- Non-destructive by default.

 
## 8.6 Overlays and banners
 
Required banners:
 
- Offline.
- Sync pending.
- Authentication expired.
- Storage low.
- Model unavailable.
- Verification failed.
- Draft awaiting approval.
- Conflict requiring attention.

 
Persistent banners must be dismissible only when dismissal does not hide a critical safety condition.
 
***
 
# 9. BUTTONS, CONTROLS AND INTERACTION CONTRACTS
 
## 9.1 Button hierarchy
 
Use four main button styles.
 
**Primary**
 
Navy background with high-contrast text. Used for the principal action.
 
**Secondary**
 
Outlined or tonal. Used for secondary actions.
 
**Tertiary**
 
Text button. Used for lower-priority actions.
 
**Destructive**
 
Semantic error styling. Used for deletion or irreversible operations.
 
Gold is primarily an accent and must not be used as an inaccessible default button treatment.
 
## 9.2 Standard control states
 
Every interactive control must support appropriate states:
 
- Enabled.
- Pressed.
- Focused.
- Selected.
- Disabled.
- Loading.
- Error.
- Unavailable.

 
## 9.3 Toggles
 
Every toggle must:
 
- Have a clear label.
- Explain its effect where necessary.
- Display its current state.
- Persist the setting where required.
- Reflect the actual service state.
- Provide immediate feedback.

 
Examples:
 
- Online Research Enabled.
- Biometric Unlock.
- Wi-Fi Only Sync.
- Offline Mode.
- Haptic Feedback.
- Dark Theme.

 
A toggle must not claim a security feature is active when the underlying capability is not configured.
 
## 9.4 Selectors
 
Use native Material 3 selectors for:
 
- Matter type.
- Jurisdiction.
- Court/forum.
- Date range.
- Provider.
- Storage destination.
- Confidentiality.
- AI operating mode.
- Export format.
- Sort order.

 
## 9.5 Text fields
 
All text fields must support:
 
- Clear labels.
- Input validation.
- Appropriate keyboard types.
- Character limits where justified.
- Error messages.
- Multiline behaviour where needed.
- Screen-reader descriptions.
- Preserved input during safe navigation.

 
Do not use placeholder text as the only label.
 
## 9.6 Search fields
 
Search must provide:
 
- Search icon.
- Clear action.
- Appropriate keyboard behaviour.
- Query persistence where appropriate.
- Empty-state feedback.
- No-results state.
- Search progress.

 
## 9.7 Checkboxes
 
Use checkboxes for independent choices.
 
Do not use checkboxes for mutually exclusive choices.
 
## 9.8 Radio groups and segmented controls
 
Use for mutually exclusive options where the number of options is small and visible.
 
## 9.9 Sliders
 
Use only when a continuous adjustable value makes sense.
 
Provide a textual value or accessible description.
 
Do not use sliders for legal dates, currency amounts or other values where precise input is essential.
 
## 9.10 Date controls
 
Use appropriate date/time pickers.
 
Display dates in the user's locale.
 
For legal evidence, preserve original date wording separately from any normalised date.
 
## 9.11 Gesture controls
 
Gestures may supplement visible controls.
 
Never make essential actions available only through:
 
- Swipe.
- Long press.
- Pinch.
- Drag.
- Hidden gesture sequences.

 
Provide an accessible button or menu equivalent.
 
***
 
# 10. MOTION, ANIMATION AND TRANSITIONS
 
## 10.1 Overall motion direction
 
Motion must be restrained, purposeful and professional.
 
The application must not feel like a gaming interface or an entertainment chatbot.
 
## 10.2 Recommended motion timings
 

|Interaction|Target duration|
|---|---:|
|Button feedback|100–150 ms|
|Small state transition|120–180 ms|
|Card expansion|160–220 ms|
|Bottom sheet|200–280 ms|
|Dialog entrance|150–220 ms|
|Navigation transition|150–250 ms|
|Splash exit|Short, approximately 150–250 ms|
 
These are design targets. Use appropriate platform and Material motion specifications where they provide a better result.
 
## 10.3 Required animations
 
- Splash progress animation.
- Screen transitions.
- Bottom-sheet entrance/exit.
- Dialog entrance/exit.
- Selected navigation feedback.
- Expand/collapse.
- Loading indicators.
- Progress updates.
- Toast/snackbar appearance.
- Success-state confirmation.
- Error-state feedback.
- Chat streaming cursor or progress.
- Skeleton loading where useful.

 
## 10.4 Animation restrictions
 
Avoid:
 
- Continuous decorative movement.
- Heavy blur.
- Large particle systems.
- Complex 3D effects.
- Large animated background artwork.
- Unnecessary looping illustrations.
- Excessive bouncing.
- Flashing or strobing.

 
These restrictions are especially important for the Redmi 15C 4G.
 
## 10.5 Reduced motion
 
Respect Android accessibility settings and system animation preferences.
 
Where reduced motion is enabled:
 
- Remove non-essential movement.
- Replace animated transitions with simple state changes.
- Preserve functional progress feedback.
- Avoid flashing or pulsing indicators.

 
***
 
# 11. FEEDBACK AND NOTIFICATION SYSTEM
 
## 11.1 Snackbar
 
Use snackbars for short, non-blocking feedback.
 
Examples:
 
- Document saved.
- Draft updated.
- Copied.
- Added to Matter.
- Offline pin removed.

 
Provide an Undo action when a safe reversible operation is available.
 
## 11.2 Toasts
 
Avoid using transient toasts for critical legal, security or financial information.
 
Prefer accessible in-app messages.
 
## 11.3 Progress indicators
 
Use:
 
- Linear progress for measurable transfer or installation.
- Circular progress for short indeterminate operations.
- Stage-based progress for multi-step legal workflows.

 
Never fabricate percentages.
 
## 11.4 Notifications
 
Use notifications only for meaningful user-visible work.
 
Examples:
 
- Long-running document import.
- Upload/download completion.
- Workflow requiring approval.
- Authentication expiry.
- Important sync conflict.

 
Respect Android notification permission and user preferences.
 
## 11.5 Haptic feedback
 
Optional haptic feedback may be used for:
 
- Important selection.
- Successful completion.
- Error acknowledgement.
- Significant confirmation.

 
Provide a setting to disable it.
 
Do not use haptics as the only form of feedback.
 
***
 
# 12. EMPTY, LOADING, ERROR AND OFFLINE STATES
 
Every major screen must be designed for all relevant states.
 
## 12.1 Empty state
 
Show:
 
- Clear explanation.
- Appropriate illustration or icon.
- Next useful action.

 
## 12.2 Loading state
 
Use skeletons or progress indicators only when they represent a genuine loading operation.
 
Do not create a skeleton that resembles unavailable content.
 
## 12.3 Error state
 
Display:
 
- What failed.
- Whether data was preserved.
- What the user can do.
- Retry where safe.
- Technical details behind an expandable section.

 
## 12.4 Partial completion
 
For workflows that partially succeed:
 
- Identify completed stages.
- Identify failed stages.
- Preserve successful work.
- Provide a retry path.
- Avoid displaying overall success when essential stages failed.

 
## 12.5 Offline state
 
The application must remain useful offline.
 
Display a clear offline indicator.
 
Keep local capabilities available.
 
Disable or defer only operations that genuinely require network access.
 
Never silently substitute remote AI inference for local inference.
 
## 12.6 Low-memory state
 
If memory pressure interrupts work:
 
- Preserve user input.
- Pause non-essential processing.
- Display a clear explanation.
- Allow safe retry.
- Do not crash the whole interface.

 
## 12.7 Low-storage state
 
Warn before starting operations that require significant storage.
 
Show:
 
- Available storage.
- Required storage where known.
- Recommended action.

 
Do not delete user files automatically.
 
***
 
# 13. RESPONSIVE AND ADAPTIVE LAYOUTS
 
## 13.1 Primary device priority
 
The first priority is the Redmi 15C 4G.
 
The application must be optimised for:
 
- Compact phone width.
- Portrait orientation.
- Limited vertical space.
- Software keyboard.
- Android gesture navigation.
- 4 GB physical memory.

 
Do not design the primary experience around a tablet or desktop and then compress it onto a phone.
 
## 13.2 Compact layouts
 
On compact windows:
 
- One primary content pane.
- Bottom navigation.
- Vertically stacked content.
- Full-width forms.
- Contextual bottom sheets.
- Minimal simultaneous panels.
- Appropriate scrolling.

 
## 13.3 Medium layouts
 
On medium windows:
 
- Consider navigation rail.
- Use wider cards.
- Allow additional content density.
- Use two-pane layouts only where useful.

 
## 13.4 Expanded layouts
 
On expanded windows:
 
- Use navigation rail or suitable navigation suite.
- Support list-detail.
- Support document/content split views.
- Support supporting panes.
- Keep the main content readable.
- Avoid excessively long line lengths.

 
## 13.5 Landscape
 
All essential workflows must remain usable in landscape.
 
Avoid forcing a portrait-only experience unless a specific platform constraint requires it.
 
## 13.6 Keyboard and input
 
When the software keyboard opens:
 
- Keep the active field visible.
- Keep essential controls accessible.
- Avoid content being obscured.
- Preserve scroll position.
- Avoid unnecessary layout jumps.

 
## 13.7 Edge-to-edge and system bars
 
Handle:
 
- Status bar.
- Navigation bar.
- Display cutouts.
- Gesture insets.
- Keyboard insets.
- System contrast.

 
Do not allow critical content or controls to be obscured by system UI.
 
***
 
# 14. ACCESSIBILITY REQUIREMENTS
 
Accessibility is a mandatory quality requirement.
 
## 14.1 Touch targets
 
Aim for at least 48 dp by 48 dp for interactive touch targets.
 
Maintain sufficient spacing between adjacent targets.
 
Where a visual icon is smaller, its effective touch area must still meet the target requirement.
 
## 14.2 TalkBack
 
Provide:
 
- Descriptive labels.
- Useful content descriptions.
- Correct roles.
- Correct selected/disabled states.
- Logical traversal order.
- Meaningful headings.
- Accessible dialog announcements.

 
Do not announce decorative icons as meaningful content.
 
## 14.3 Font scaling
 
Support Android font scaling.
 
Do not truncate essential legal information when the user increases text size.
 
Allow long content to scroll.
 
Avoid fixed-height text containers that clip content.
 
## 14.4 Contrast
 
Use sufficient text and component contrast.
 
Validate normal and large text, icons, controls and focus indicators.
 
Do not use pale gold for small text on white.
 
## 14.5 Colour independence
 
Do not rely solely on colour to communicate:
 
- Success.
- Failure.
- Selection.
- Verification.
- Confidentiality.
- Warning.
- Sync status.

 
Use labels, icons and shapes.
 
## 14.6 Keyboard and switch access
 
Support accessible navigation through appropriate Android input mechanisms.
 
No core action may require a gesture with no accessible alternative.
 
## 14.7 Focus management
 
When a dialog opens:
 
- Move focus appropriately.
- Keep focus within modal interaction where required.
- Restore focus when dismissed.

 
When navigation changes:
 
- Ensure focus moves to an appropriate screen heading or content area.

 
## 14.8 Accessibility testing
 
Test with:
 
- TalkBack.
- Android Accessibility Scanner.
- Large font settings.
- Display scaling.
- High-contrast settings where available.
- Switch Access.
- Reduced motion.
- Landscape and split-screen.

 
***
 
# 15. DATA PRESENTATION AND LEGAL CONTENT DESIGN
 
## 15.1 Legal content readability
 
Legal material is often lengthy and structurally complex.
 
The interface must support:
 
- Clear headings.
- Paragraph numbering.
- Indented quotations.
- Footnotes.
- Citation chips.
- Tables.
- Lists.
- Source references.
- Warnings.
- Unverified-content labels.

 
## 15.2 Legal status labels
 
Use precise labels:
 
- Verified Source.
- Primary Source.
- Secondary Source.
- Currentness Checked.
- Historical Version.
- Currentness Unknown.
- Unverified Citation.
- Draft.
- Awaiting Review.
- Approved.

 
Do not use `Verified` as a generic decorative badge.
 
## 15.3 Confidentiality labels
 
Display meaningful classifications:
 
- Public.
- Internal.
- Confidential.
- Highly Confidential.
- Privileged or Legally Protected.

 
Do not use a colour badge alone to communicate confidentiality.
 
## 15.4 Document status labels
 
Use:
 
- Imported.
- Extracting.
- OCR Processing.
- Indexing.
- Indexed.
- Cached.
- Pinned Offline.
- Cloud Only.
- Stale.
- Conflict.
- Failed.

 
These must map to actual document processing states.
 
***
 
# 16. FRONTEND STATE AND INTERACTION ARCHITECTURE
 
## 16.1 Architecture
 
Use:
 
- Jetpack Compose.
- Material 3.
- ViewModels.
- Unidirectional data flow.
- Kotlin StateFlow.
- Lifecycle-aware state collection.
- Navigation state management.
- Repository-backed data.

 
## 16.2 UI state
 
Every screen must explicitly represent its relevant state.
 
Examples:
 
- Initial.
- Loading.
- Content.
- Empty.
- Error.
- Offline.
- Partial.
- Requires approval.

 
Avoid multiple unrelated Boolean variables that permit contradictory UI states.
 
## 16.3 Persistence
 
Preserve:
 
- Active matter.
- Last safe destination.
- Search state where appropriate.
- Draft content.
- Conversation state.
- Import progress.
- Workflow progress.
- Selected source scope where appropriate.

 
Do not keep large document bodies or large inference contexts in Compose state.
 
## 16.4 Functional controls
 
Every button, menu item, selector, toggle and interactive card must have an implemented action.
 
If the underlying capability is not configured:
 
- Display a clear unavailable state.
- Explain what is missing.
- Provide an appropriate next step.
- Do not simulate success.

 
## 16.5 Navigation tests
 
Test:
 
- Every primary destination.
- Every secondary destination.
- Nested navigation.
- Back behaviour.
- Dialog dismissal.
- State restoration.
- Process recreation.
- Deep links where implemented.
- Navigation while a task is running.

 
***
 
# 17. PERFORMANCE AND RESOURCE REQUIREMENTS
 
## 17.1 Target hardware
 
The Redmi 15C 4G has 4 GB physical RAM.
 
The frontend must not compete unnecessarily with the native AI runtime, document parser or OCR operations.
 
## 17.2 UI performance
 
- Use lazy lists for long collections.
- Avoid rendering large document collections all at once.
- Avoid unnecessary recomposition.
- Use stable keys.
- Avoid expensive calculations during composition.
- Keep animations lightweight.
- Use appropriate image sizing.
- Avoid excessive bitmap retention.
- Avoid heavy visual effects.

 
## 17.3 AI and document task coexistence
 
The UI must reflect the actual task state.
 
If document indexing is paused while the model is active, show that state.
 
Do not make the UI appear frozen while native inference or parsing occurs.
 
## 17.4 Background processing
 
Use WorkManager for appropriate persistent operations.
 
The UI must display durable job state.
 
Do not rely on an Activity or screen remaining alive to complete important document operations.
 
## 17.5 Process death
 
The application must recover safely when Android terminates its process.
 
On relaunch:
 
- Restore navigation where possible.
- Restore saved drafts.
- Restore task state.
- Resume only operations that can safely resume.
- Verify unfinished file operations.
- Never mark incomplete work as successful.

 
***
 
# 18. BRAND AND UI COMPONENT LIBRARY
 
Build reusable components rather than creating visually inconsistent controls on each screen.
 
Required component families:
 
## 18.1 Navigation components
 
- AskDubeBottomNavigation.
- AskDubeNavigationRail.
- AskDubeTopAppBar.
- AskDubeDrawer.
- AskDubeBreadcrumbs where appropriate.

 
## 18.2 Buttons
 
- PrimaryButton.
- SecondaryButton.
- TertiaryButton.
- DestructiveButton.
- IconActionButton.
- LoadingButton.

 
## 18.3 Cards
 
- MatterCard.
- DocumentCard.
- ResearchResultCard.
- WorkflowCard.
- ProviderCard.
- StatusCard.
- EvidenceCard.
- ReportCard.

 
## 18.4 Inputs
 
- SearchField.
- MultilineInput.
- ValidatedTextField.
- DateSelector.
- DropdownSelector.
- FilterChip.
- CheckboxField.
- ToggleField.

 
## 18.5 Status components
 
- StatusBadge.
- ProgressIndicator.
- OfflineBanner.
- WarningBanner.
- ErrorBanner.
- VerificationLabel.
- ConfidentialityLabel.

 
## 18.6 Content components
 
- CitationChip.
- SourceReference.
- LegalParagraph.
- LegalHeading.
- EvidenceReference.
- TimelineEvent.
- DocumentMetadata.
- FinancialValue.
- EmptyState.
- ErrorState.

 
## 18.7 Overlay components
 
- StandardDialog.
- ConfirmationDialog.
- FullScreenSheet.
- ContextBottomSheet.
- SelectionSheet.
- ErrorDetailsSheet.

 
All reusable components must use the same design tokens, typography and accessibility conventions.
 
***
 
# 19. SECURITY AND PRIVACY IN THE FRONTEND
 
## 19.1 Confidentiality awareness
 
The UI must make the data destination clear when it matters.
 
Before a user initiates external sharing, cloud upload or online research, explain the operation and its privacy implications.
 
## 19.2 AI execution visibility
 
Display whether the current operation is:
 
- Local inference.
- Online legal research.
- Local document retrieval.
- Cloud file transfer.

 
Do not present online search as remote AI inference.
 
## 19.3 Sensitive actions
 
Require confirmation and, where configured, local reauthentication for:
 
- External sharing.
- Remote deletion.
- Matter deletion.
- Key destruction.
- Recovery changes.
- Provider connection changes.
- High-risk exports.

 
## 19.4 Secure presentation
 
Avoid displaying:
 
- API keys.
- OAuth tokens.
- Secret credentials.
- Raw cryptographic keys.
- Full authentication assertions.

 
Mask account identifiers where appropriate.
 
## 19.5 Clipboard and screenshots
 
Where the application displays highly sensitive information, apply the configured privacy policy.
 
Do not globally disable ordinary user copying or screenshots without a clear requirement.
 
For particularly sensitive screens, provide an appropriate protection option and explain its effect.
 
## 19.6 No misleading security indicators
 
Do not show a shield icon or `Encrypted` label merely because the device supports Keystore.
 
Show only the verified state of the relevant data and security operation.
 
***
 
# 20. SCREEN-BY-SCREEN EMPTY, ERROR AND SUCCESS STATE MATRIX
 
Every major screen must implement applicable states.
 

|Screen|Empty|Loading|Error|Success/complete|
|---|---|---|---|---|
|Home|First-use guidance|Dashboard refresh|Data unavailable|Dashboard ready|
|Chat|Suggested prompts|Model generating|Inference failure|Response complete|
|Matters|Create first matter|Loading matters|Database failure|Matter saved|
|Library|Import first document|Loading files|Provider/parser error|File imported|
|Import|Select a source|Import progress|File access failure|Import complete|
|Cloud|Connect provider|Connecting/syncing|Authentication/provider error|Connected|
|Research|Enter research question|Searching|Provider unavailable|Results returned|
|Forensic|Start an audit|Audit progress|Stage failure|Audit completed/partial|
|Chronology|Add first event|Loading events|Source unavailable|Event saved|
|Evidence|Add evidence|Loading register|Integrity failure|Evidence recorded|
|Drafting|Create first draft|Saving/generating|Export failure|Draft saved|
|Workflow|Select workflow|Execution|Tool failure|Stage completed|
|Reports|Generate report|Building report|Export failure|Report generated|
|Settings|Default values|Loading settings|Configuration error|Setting saved|
|Security|Setup required|Authenticating|Authentication failure|Unlocked/configured|
 
Success must mean the underlying operation succeeded, not merely that the user tapped a button.
 
***
 
# 21. FRONTEND FUNCTIONAL ACCEPTANCE CRITERIA
 
## 21.1 Branding
 
- Official navy and gold palette implemented.
- Logo variants available.
- Typography and spacing consistent.
- No placeholder branding.
- Correct launcher and splash assets.

 
## 21.2 Splash
 
- Navy background.
- Centred AskDube logo.
- Short gold progress animation.
- Automatic dismissal.
- No Enter button.
- No model download blocking.
- No cloud dependency.
- Short launch target measured on reference handset.

 
## 21.3 Navigation
 
- Five primary mobile destinations.
- More screen with secondary navigation.
- Back navigation works.
- Navigation state is preserved.
- Adaptive navigation is implemented.

 
## 21.4 Home
 
- Quick actions function.
- Matter cards open the correct matter.
- Recent documents open correctly.
- System indicators reflect real state.
- Background jobs show actual progress.

 
## 21.5 Chat
 
- All four operating modes available.
- Matter selection works.
- Source selection works.
- Local inference state is accurate.
- Streaming works where supported.
- Stop works.
- Citations open the correct source.
- Drafts/conversations persist.

 
## 21.6 Matters
 
- Create, open, edit and archive work.
- Matter detail sections are accessible.
- Matter data remains correctly isolated.
- Destructive actions are confirmed.

 
## 21.7 Library
 
- Import works.
- Search works.
- Filters work.
- Preview works for declared formats.
- Versions are preserved.
- Local and remote deletion are distinct.

 
## 21.8 Research
 
- Search controls work.
- Privacy preview works.
- Sources are displayed with metadata.
- Citation/source details open.
- Unverified sources are labelled.

 
## 21.9 Forensic workbench
 
- Audit wizard works.
- Scope selection works.
- Progress reflects real operations.
- Results sections open.
- Review states persist.
- Export works where implemented.

 
## 21.10 Drafting
 
- Draft creation works.
- Editing works.
- Save state is accurate.
- Review warnings are visible.
- Approval is explicit.
- Export produces the selected format.

 
## 21.11 Settings and security
 
- Toggles change real configuration.
- Authentication flows are genuine.
- Encryption states are truthful.
- Provider connections are genuine.
- Recovery settings reflect actual implementation.

 
## 21.12 Accessibility
 
- Touch targets meet the 48 dp target wherever practical.
- TalkBack semantics are implemented.
- Font scaling works.
- Focus is managed.
- Contrast is tested.
- Gestures have accessible alternatives.

 
## 21.13 Responsiveness
 
- Compact phone layouts work.
- Landscape works.
- Medium/expanded layouts adapt.
- Split-screen does not break navigation.
- Keyboard does not obscure essential controls.

 
***
 
# 22. TESTING AND VISUAL QUALITY ASSURANCE
 
## 22.1 Visual testing
 
Test all screens for:
 
- Correct spacing.
- Consistent typography.
- Brand compliance.
- Alignment.
- Text clipping.
- Icon consistency.
- Touch target dimensions.
- Empty states.
- Error states.
- Dark theme.
- Font scaling.

 
## 22.2 Functional testing
 
Test all buttons, switches, selectors, dialogs, menus and navigation transitions.
 
No inert decorative control may be presented as a working feature.
 
## 22.3 Device testing
 
Primary test device:
 
Xiaomi Redmi 15C 4G, 4 GB physical RAM, MediaTek Helio G81-Ultra.
 
Test:
 
- Portrait.
- Landscape.
- Keyboard open.
- Low memory.
- Low storage.
- Offline.
- Network interruption.
- Process recreation.
- Large font settings.
- Long legal documents.
- Large matter lists.
- Long chat conversations.

 
## 22.4 Accessibility testing
 
Use:
 
- TalkBack.
- Accessibility Scanner.
- Automated Compose UI checks.
- Large font settings.
- Switch Access.
- Reduced motion.

 
## 22.5 Regression testing
 
Every significant design-system or navigation change must trigger regression testing of affected screens.
 
Do not fix one screen by breaking a shared component used by several other screens.
 
***
 
# 23. IMPLEMENTATION SEQUENCE
 
The frontend must be implemented sequentially.
 
## Stage 1 — Brand foundation
 
Deliver:
 
- Logo system.
- Colour tokens.
- Typography.
- Spacing.
- Shapes.
- Icons.
- Theme.
- Light/dark mode foundation.

 
Acceptance: the visual identity is consistent and reusable.
 
## Stage 2 — Application shell
 
Deliver:
 
- Native Activity.
- Splash.
- Navigation.
- Top app bar.
- Bottom navigation.
- More screen.
- Responsive navigation.

 
Acceptance: all primary and secondary destinations can be navigated.
 
## Stage 3 — Onboarding and security screens
 
Deliver:
 
- Welcome.
- Privacy.
- Device compatibility.
- Local unlock setup.
- Passkey integration state.
- Recovery.
- Model setup.

 
Acceptance: onboarding is functional and does not falsely claim unavailable services.
 
## Stage 4 — Home and Chat
 
Deliver:
 
- Dashboard.
- Quick actions.
- Recent items.
- System state.
- Chat workspace.
- Mode selector.
- Source selector.
- Composer.
- Response rendering.
- Citation components.

 
Acceptance: user can navigate from Home into a functioning chat workflow.
 
## Stage 5 — Matters and Library
 
Deliver:
 
- Matter list.
- Matter creation.
- Matter detail.
- Matter sections.
- Library.
- Document detail.
- Preview.
- Version history.

 
Acceptance: matter and document workflows function with persistent state.
 
## Stage 6 — Import and cloud connections
 
Deliver:
 
- Import source sheet.
- Import configuration.
- Import queue.
- Extraction review.
- Provider connection screens.
- Sync management.
- Conflict resolution.

 
Acceptance: UI accurately reflects real import and provider operations.
 
## Stage 7 — Legal research
 
Deliver:
 
- Research home.
- Query input.
- Filters.
- Privacy confirmation.
- Results.
- Source reader.
- Authority comparison.
- Saved research.

 
Acceptance: online research is clearly distinguished from local AI inference.
 
## Stage 8 — Forensic investigation
 
Deliver:
 
- Audit wizard.
- Audit progress.
- Source inventory.
- Chronology.
- Parties.
- Obligations.
- Financial reconciliation.
- Contradiction matrix.
- Evidence mapping.
- Review workflow.

 
Acceptance: the full forensic workspace is navigable and connected to the actual workflow engine.
 
## Stage 9 — Drafting and reporting
 
Deliver:
 
- Drafting home.
- Creation wizard.
- Editor.
- Review panel.
- Approval.
- Export.
- Reports.
- Presentation preview.

 
Acceptance: document work is persistent, reviewable and exportable.
 
## Stage 10 — Settings and diagnostics
 
Deliver:
 
- Profile.
- Security.
- Encryption status.
- Model management.
- Research settings.
- Storage.
- Offline settings.
- Accessibility.
- Help.
- About.
- Diagnostics.

 
Acceptance: all settings reflect real application configuration.
 
## Stage 11 — Complete visual and functional QA
 
Deliver:
 
- Responsive refinements.
- Accessibility fixes.
- Performance refinements.
- Error/empty state completion.
- Navigation regression testing.
- Device validation report.

 
Acceptance: all declared frontend acceptance criteria pass or are explicitly recorded as outstanding.
 
***
 
# 24. REQUIRED FRONTEND DELIVERABLES
 
The implementation team must deliver:
 
1. Complete native Android frontend.
2. Complete AskDube design system.
3. Final logo and brand asset package.
4. Native splash-screen implementation.
5. Complete onboarding screens.
6. Complete five-destination navigation.
7. Home dashboard.
8. Chat workspace.
9. Matter management interface.
10. Unified document library.
11. Import and ingestion interface.
12. Cloud storage interface.
13. Legal research interface.
14. Forensic investigation interface.
15. Chronology interface.
16. Evidence interface.
17. Party/authority/obligation interfaces.
18. Financial reconciliation interface.
19. Drafting/document studio.
20. Workflow and skills interface.
21. Reports and presentations interface.
22. Settings and security interface.
23. All required dialogs and sheets.
24. Reusable component library.
25. Light and dark themes.
26. Accessibility implementation.
27. Responsive/adaptive layouts.
28. Loading, error, empty and success states.
29. UI and interaction tests.
30. Device-specific visual QA report.

 
All deliverables must be integrated into the actual Android project.
 
Do not deliver isolated mockups as a substitute for implemented Compose screens.
 
***
 
# 25. NON-NEGOTIABLE DESIGN AND IMPLEMENTATION RESTRICTIONS
 
The following are prohibited:
 
- Replacing the native Android application with a PWA.
- Using a WebView as the main application interface.
- Replacing the established five-destination mobile navigation without approval.
- Replacing the navy-and-gold brand identity with a different colour scheme.
- Adding an Enter button to the splash screen.
- Keeping the splash visible while the AI model downloads.
- Creating a second artificial loading splash after the native splash.
- Displaying fabricated AI status.
- Displaying fabricated encryption status.
- Displaying fake legal verification.
- Displaying simulated cloud connection success.
- Creating non-functional buttons.
- Creating controls that silently discard data.
- Making destructive actions the default.
- Making gestures the only way to perform important actions.
- Sending confidential document content to external AI inference providers.
- Using inaccessible gold text on white.
- Using excessive animation or resource-heavy visual effects.
- Hiding important error states.
- Claiming untested features are complete.
- Substituting static sample data for production-connected functionality.
- Omitting screens because their implementation is inconvenient.

 
Any material deviation from this specification must be documented and approved before implementation.
 
***
 
# 26. FINAL PRODUCT ACCEPTANCE STANDARD
 
The AskDube frontend is accepted only when it provides a cohesive, fully integrated, native Android user experience.
 
The final application must:
 
- Preserve the exact established brand direction.
- Display the specified navy-and-gold splash screen.
- Automatically dismiss the splash without an Enter button.
- Present the five primary navigation destinations.
- Provide all required operational screens.
- Provide the specified overlays, dialogs, menus and sheets.
- Implement all relevant controls.
- Reflect actual system and backend states.
- Preserve user work.
- Support accessible interaction.
- Adapt to available screen space.
- Remain usable on the 4 GB target handset.
- Respect privacy and confidentiality boundaries.
- Avoid misleading legal, AI and security indicators.
- Pass the defined functional, visual, accessibility and device tests.

 
A frontend feature is not complete merely because it looks correct.
 
Its behaviour, state, navigation, persistence, security implications and error handling must also be correct.
 
**The final standard is a polished, professional, complete and genuinely functional AskDube legal workspace—not a collection of attractive screens, a static prototype or a superficial chatbot interface.**
 
***
 
# 27. AUTHORITATIVE DESIGN AND PLATFORM REFERENCES
 
The implementation team must use current official documentation and validate the versions compatible with the project.
 
## Android and Jetpack Compose
 
- Android Developers: https://developer.android.com/
- Jetpack Compose: https://developer.android.com/compose
- Material 3: https://developer.android.com/develop/ui/compose/designsystems/material3
- Android app architecture: https://developer.android.com/topic/architecture
- Adaptive apps: https://developer.android.com/develop/adaptive-apps
- Window size classes: https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes
- Adaptive app guidance: https://developer.android.com/develop/adaptive-apps/guides/adaptive-dos-and-donts

 
## Splash and accessibility
 
- Android SplashScreen: https://developer.android.com/develop/ui/views/launch/splash-screen
- SplashScreen API: https://developer.android.com/reference/androidx/core/splashscreen/SplashScreen
- Android accessibility: https://developer.android.com/guide/topics/ui/accessibility/apps
- Android mobile accessibility design: https://developer.android.com/design/ui/mobile/guides/foundations/accessibility

 
## Security and authentication
 
- Credential Manager: https://developer.android.com/identity/sign-in/credential-manager
- Biometric authentication: https://developer.android.com/identity/sign-in/biometric-auth
- Android Keystore: https://developer.android.com/privacy-and-security/keystore

 
## Core product and engineering documents
 
- `AskDube_PRODUCT_BRIEF.md`
- `AGENTS.md`

 
These documents must be read before implementation and kept aligned with this frontend specification.
 
***
 
# FINAL IMPLEMENTATION DIRECTIVE
 
Implement the entire AskDube frontend exactly as specified in this document and in alignment with the controlling product and engineering documents.
 
Treat this specification as the definitive frontend scope.
 
Work sequentially, preserve the established design decisions, implement every required screen and interaction, and verify the result on the actual target device.
 
Do not substitute a prototype, static mockup or partially functional interface for the complete product.
 
Do not claim completion without implementation and test evidence.
 
**The objective is to deliver AskDube as a unified, premium, secure, accessible and fully functional native Android legal intelligence and litigation workspace, with the specified navy-and-gold identity and exact automatic splash-screen experience.**