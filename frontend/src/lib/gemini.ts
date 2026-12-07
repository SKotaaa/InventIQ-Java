import { api } from './api';
import { DemandPredictionResponse } from '../types';

export const generateDemandPrediction = async (
  productName: string,
  currentStock: number,
  category: string,
  minStock?: number
): Promise<DemandPredictionResponse> => {
  return api.predictions.generate({
    productName,
    currentStock,
    category,
    minStock,
  });
};
