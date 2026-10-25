                    <section class="sg-card create-section">
                        <h2 class="create-section__title"><span class="create-section__num">4</span><span data-i18n="create.sections.cargo"></span></h2>
                        <div class="sg-form-grid sg-form-grid--2">
                            <div class="sg-field">
                                <label class="sg-label" for="cargo-type" data-i18n="fields.cargoType"></label>
                                <input class="sg-input" id="cargo-type" name="cargoType" type="text" maxlength="200" required data-i18n-placeholder="create.placeholders.cargoType">
                            </div>
                            <div class="sg-field">
                                <label class="sg-label" for="cargo-weight" data-i18n="fields.weightKg"></label>
                                <input class="sg-input" id="cargo-weight" name="weightKg" type="number" inputmode="decimal" min="0" step="any" required data-i18n-placeholder="create.placeholders.weight">
                                <p class="sg-hint" data-i18n="create.hints.weight"></p>
                            </div>
                            <div class="sg-field sg-field--wide">
                                <label class="sg-label" for="cargo-dimensions" data-i18n="fields.dimensions"></label>
                                <textarea class="sg-textarea" id="cargo-dimensions" name="dimensions" maxlength="1000" required data-i18n-placeholder="create.placeholders.dimensions"></textarea>
                                <p class="sg-hint" data-i18n="create.hints.dimensions"></p>
                            </div>
                            <div class="sg-field">
                                <label class="sg-label" for="cargo-loaders" data-i18n="fields.loaders"></label>
                                <select class="sg-select" id="cargo-loaders" name="loaders">
                                    <option value="0" data-i18n="loaders.0"></option>
                                    <option value="1" data-i18n="loaders.1"></option>
                                    <option value="2" data-i18n="loaders.2"></option>
                                    <option value="3" data-i18n="loaders.3"></option>
                                </select>
                                <p class="sg-hint" data-i18n="create.hints.loaders"></p>
                            </div>
                        </div>
                    </section>