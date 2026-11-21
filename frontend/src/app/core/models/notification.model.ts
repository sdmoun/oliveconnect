export interface AppNotification {
  id: string;
  destinataireId: string;
  typeEvenement: string;
  message: string;
  lue: boolean;
  dateEnvoi: string;
}
