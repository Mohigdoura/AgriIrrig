const parcelForm = document.getElementById('parcel-form');
const parcelSelect = document.getElementById('parcel-select');
const parcelDetails = document.getElementById('parcel-details');
const saveParcelButton = document.getElementById('save-parcel');
const recommendationButton = document.getElementById('get-recommendation');
const parcelStatus = document.getElementById('parcel-status');
const recommendationStatus = document.getElementById('recommendation-status');
const historyStatus = document.getElementById('history-status');
const historyList = document.getElementById('history');
const result = document.getElementById('result');
const resultDecision = document.getElementById('result-decision');
const resultVolume = document.getElementById('result-volume');
const resultExplanation = document.getElementById('result-explanation');
const decimal = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 4 });
const dateTime = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'medium' });

let historyRequest;
let recommendationPending = false;

async function requestJson(path, options) {
    const response = await fetch(path, options);
    if (!response.ok) {
        const failure = new Error(`HTTP ${response.status}`);
        failure.status = response.status;
        throw failure;
    }
    return response.json();
}

function postJson(path, payload) {
    return requestJson(path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
    });
}

function setStatus(element, message, isError = false) {
    element.classList.toggle('error', isError);
    element.textContent = message;
}

function addParcelOption(parcel) {
    parcelSelect.add(new Option(`${parcel.name} · ${parcel.location}`, parcel.id));
}

function updateRecommendationButton() {
    recommendationButton.disabled = !parcelSelect.value || recommendationPending;
}

function selectionChanged() {
    const parcelId = parcelSelect.value;
    parcelDetails.textContent = parcelId ? `Identifiant de la parcelle : ${parcelId}` : 'Choisissez une parcelle.';
    setStatus(recommendationStatus, '');
    result.hidden = true;
    updateRecommendationButton();
    refreshHistory();
}

function decisionLabel(recommendation) {
    return recommendation.irrigate ? 'Irriguer' : 'Ne pas irriguer';
}

function renderResult(recommendation) {
    const measured = decimal.format(recommendation.moisturePercent);
    const threshold = decimal.format(recommendation.moistureThresholdPercent);
    resultDecision.textContent = decisionLabel(recommendation);
    resultVolume.textContent = `${decimal.format(recommendation.recommendedLiters)} L`;
    if (recommendation.irrigate) {
        const water = decimal.format(recommendation.dailyWaterRequirementMm);
        resultExplanation.textContent = `L’humidité du sol (${measured} %) est inférieure au seuil de ${threshold} %. `
            + `Le volume couvre une journée de besoins en eau de la culture (${water} mm).`;
    } else {
        resultExplanation.textContent = `L’humidité du sol (${measured} %) atteint ou dépasse le seuil de ${threshold} %. `
            + 'Aucun arrosage n’est recommandé.';
    }
    result.hidden = false;
}

function historyEntry(recommendation) {
    const item = document.createElement('li');
    const summary = document.createElement('span');
    summary.textContent = `${decisionLabel(recommendation)} · ${decimal.format(recommendation.recommendedLiters)} L`
        + ` · Humidité ${decimal.format(recommendation.moisturePercent)} %`;
    const timestamp = document.createElement('time');
    timestamp.dateTime = recommendation.createdAt;
    timestamp.textContent = dateTime.format(new Date(recommendation.createdAt));
    item.append(summary, timestamp);
    return item;
}

async function refreshHistory(showLatest = true) {
    historyRequest?.abort();
    historyList.replaceChildren();
    const parcelId = parcelSelect.value;
    if (!parcelId) {
        setStatus(historyStatus, 'Sélectionnez une parcelle pour voir son historique.');
        return;
    }

    historyRequest = new AbortController();
    const { signal } = historyRequest;
    setStatus(historyStatus, 'Chargement de l’historique…');
    try {
        const query = new URLSearchParams({ parcelId });
        const recommendations = await requestJson(`/api/recommendations?${query}`, { signal });
        if (signal.aborted) return;

        historyList.replaceChildren(...recommendations.map(historyEntry));
        setStatus(historyStatus, recommendations.length ? '' : 'Aucune recommandation pour cette parcelle.');
        if (showLatest && recommendations.length) renderResult(recommendations[0]);
    } catch {
        if (!signal.aborted) setStatus(historyStatus, 'Impossible de charger l’historique. Actualisez la page.', true);
    }
}

parcelForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    const data = new FormData(parcelForm);
    saveParcelButton.disabled = true;
    setStatus(parcelStatus, 'Création de la parcelle…');
    try {
        const parcel = await postJson('/api/parcels', {
            name: data.get('name').trim(),
            areaHectares: Number(data.get('areaHectares')),
            cropCode: data.get('cropCode').trim().toUpperCase(),
            location: data.get('location').trim(),
        });
        addParcelOption(parcel);
        parcelSelect.value = parcel.id;
        parcelForm.reset();
        selectionChanged();
        setStatus(parcelStatus, 'Parcelle créée.');
    } catch (error) {
        const message = error.status === 400 ? 'Vérifiez les champs de la parcelle.' : 'Impossible de créer la parcelle.';
        setStatus(parcelStatus, message, true);
    } finally {
        saveParcelButton.disabled = false;
    }
});

parcelSelect.addEventListener('change', selectionChanged);

recommendationButton.addEventListener('click', async () => {
    const parcelId = parcelSelect.value;
    recommendationPending = true;
    updateRecommendationButton();
    setStatus(recommendationStatus, 'Calcul de la recommandation…');
    try {
        const recommendation = await postJson('/api/recommendations', { parcelId: Number(parcelId) });
        if (parcelSelect.value !== parcelId) return;
        renderResult(recommendation);
        setStatus(recommendationStatus, 'Recommandation enregistrée.');
        refreshHistory(false);
    } catch (error) {
        if (parcelSelect.value !== parcelId) return;
        let message = 'Impossible de calculer la recommandation. Réessayez.';
        if (error.status === 422) {
            message = 'Vérifiez que cette parcelle possède une mesure d’humidité et une culture du référentiel.';
        } else if (error.status === 404) {
            message = 'Cette parcelle est introuvable. Actualisez la page.';
        }
        setStatus(recommendationStatus, message, true);
    } finally {
        recommendationPending = false;
        updateRecommendationButton();
    }
});

async function loadParcels() {
    try {
        const parcels = await requestJson('/api/parcels');
        parcels.forEach(addParcelOption);
        if (parcels.length) {
            parcelSelect.value = parcels[0].id;
            selectionChanged();
        }
    } catch {
        setStatus(parcelStatus, 'Impossible de charger les parcelles. Actualisez la page pour réessayer.', true);
    } finally {
        saveParcelButton.disabled = false;
    }
}

loadParcels();
